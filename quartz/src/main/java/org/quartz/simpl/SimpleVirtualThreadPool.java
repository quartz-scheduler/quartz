/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025, 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */

package org.quartz.simpl;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.quartz.SchedulerConfigException;
import org.quartz.spi.ThreadPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A {@link ThreadPool} implementation that executes jobs on Java virtual
 * threads when running on Java 21 or newer.
 *
 * <p>
 * This class is compiled for Java 11 and discovers the virtual-thread executor
 * through reflection. It is not used unless explicitly configured, for example:
 * </p>
 *
 * <pre>
 * org.quartz.threadPool.class = org.quartz.simpl.SimpleVirtualThreadPool
 * </pre>
 *
 * <p>
 * On Java versions without virtual-thread support, {@link #initialize()} throws
 * a {@link SchedulerConfigException}.
 * </p>
 *
 * <p>
 * By default the pool is unbounded. Set {@code threadCount} to a positive value
 * to limit the number of concurrently executing jobs.
 * </p>
 */
public class SimpleVirtualThreadPool implements ThreadPool {

    private static final Method NEW_VIRTUAL_THREAD_EXECUTOR = findVirtualThreadExecutorMethod();

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final Object lifecycleLock = new Object();

    private final AtomicLong threadSequence = new AtomicLong();

    private ExecutorService executor;

    private boolean shutdown;

    private int activeThreads;

    private int threadCount = Integer.MAX_VALUE;

    private int threadPriority = Thread.NORM_PRIORITY;

    private boolean makeThreadsDaemons = true;

    private boolean inheritContextClassLoader;

    private boolean inheritThreadGroup;

    private String threadNamePrefix;

    private String schedulerInstanceName;

    private String schedulerInstanceId;

    private ClassLoader jobThreadContextClassLoader;

    /**
     * Returns whether the current JVM supports virtual-thread executors.
     */
    public static boolean isVirtualThreadSupported() {
        return NEW_VIRTUAL_THREAD_EXECUTOR != null;
    }

    private static Method findVirtualThreadExecutorMethod() {
        try {
            return Executors.class.getMethod("newVirtualThreadPerTaskExecutor");
        } catch (NoSuchMethodException | SecurityException e) {
            return null;
        }
    }

    @Override
    public void initialize() throws SchedulerConfigException {
        synchronized (lifecycleLock) {
            if (executor != null) {
                return;
            }
            if (shutdown) {
                throw new SchedulerConfigException("ThreadPool has been shut down.");
            }
            if (threadCount <= 0) {
                throw new SchedulerConfigException("Thread count must be > 0");
            }
            if (threadPriority <= 0 || threadPriority > Thread.MAX_PRIORITY) {
                throw new SchedulerConfigException(
                        "Thread priority must be > 0 and <= " + Thread.MAX_PRIORITY);
            }

            Method factory = NEW_VIRTUAL_THREAD_EXECUTOR;
            if (factory == null) {
                throw new SchedulerConfigException(
                        "Virtual threads are not supported on this Java runtime; Java 21 or later is required.");
            }

            try {
                executor = (ExecutorService) factory.invoke(null);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                throw new SchedulerConfigException(
                        "Unable to create virtual thread executor: " + cause.getMessage(), cause);
            } catch (ReflectiveOperationException | ClassCastException e) {
                throw new SchedulerConfigException(
                        "Unable to create virtual thread executor: " + e.getMessage(), e);
            }

            if (inheritContextClassLoader) {
                jobThreadContextClassLoader = Thread.currentThread().getContextClassLoader();
            }
        }
    }

    @Override
    public boolean runInThread(Runnable runnable) {
        if (runnable == null) {
            return false;
        }

        final ExecutorService currentExecutor;
        final String effectivePrefix;
        final ClassLoader contextClassLoader;

        synchronized (lifecycleLock) {
            boolean interrupted = false;
            while (!shutdown && activeThreads >= threadCount) {
                try {
                    lifecycleLock.wait(500L);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            if (shutdown || executor == null) {
                return false;
            }

            activeThreads++;
            currentExecutor = executor;
            effectivePrefix = threadNamePrefix != null
                    ? threadNamePrefix
                    : (schedulerInstanceName != null ? schedulerInstanceName : "Quartz") + "_VirtualWorker";
            contextClassLoader = jobThreadContextClassLoader;
        }

        try {
            currentExecutor.execute(() -> {
                Thread currentThread = Thread.currentThread();
                try {
                    currentThread.setName(effectivePrefix + "-" + threadSequence.incrementAndGet());
                    if (contextClassLoader != null) {
                        currentThread.setContextClassLoader(contextClassLoader);
                    }
                    runnable.run();
                } finally {
                    synchronized (lifecycleLock) {
                        activeThreads--;
                        lifecycleLock.notifyAll();
                    }
                }
            });
            return true;
        } catch (RejectedExecutionException e) {
            synchronized (lifecycleLock) {
                activeThreads--;
                lifecycleLock.notifyAll();
            }
            log.debug("Unable to submit job to virtual thread executor; thread pool is shut down.", e);
            return false;
        }
    }

    @Override
    public int blockForAvailableThreads() {
        synchronized (lifecycleLock) {
            boolean interrupted = false;
            while (!shutdown && activeThreads >= threadCount) {
                try {
                    lifecycleLock.wait(500L);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            if (shutdown) {
                return 0;
            }
            return threadCount == Integer.MAX_VALUE
                    ? Integer.MAX_VALUE
                    : threadCount - activeThreads;
        }
    }

    @Override
    public void shutdown(boolean waitForJobsToComplete) {
        final ExecutorService currentExecutor;
        synchronized (lifecycleLock) {
            shutdown = true;
            currentExecutor = executor;
            lifecycleLock.notifyAll();
        }

        if (currentExecutor == null) {
            return;
        }

        currentExecutor.shutdown();
        if (!waitForJobsToComplete) {
            return;
        }

        boolean interrupted = false;
        try {
            while (!currentExecutor.isTerminated()) {
                try {
                    currentExecutor.awaitTermination(1L, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public int getPoolSize() {
        return threadCount;
    }

    @Override
    public void setInstanceId(String schedInstId) {
        this.schedulerInstanceId = schedInstId;
    }

    @Override
    public void setInstanceName(String schedName) {
        this.schedulerInstanceName = schedName;
    }

    /**
     * Maximum number of concurrently executing jobs. Defaults to
     * {@link Integer#MAX_VALUE} (unbounded).
     */
    public void setThreadCount(int count) {
        this.threadCount = count;
    }

    public int getThreadCount() {
        return threadCount;
    }

    /**
     * Accepted for configuration compatibility with {@link SimpleThreadPool}.
     * Virtual threads do not use thread priorities.
     */
    public void setThreadPriority(int priority) {
        this.threadPriority = priority;
    }

    public int getThreadPriority() {
        return threadPriority;
    }

    /**
     * Accepted for configuration compatibility with {@link SimpleThreadPool}.
     * Virtual threads are always daemon threads.
     */
    public void setMakeThreadsDaemons(boolean makeThreadsDaemons) {
        this.makeThreadsDaemons = makeThreadsDaemons;
    }

    public boolean isMakeThreadsDaemons() {
        return makeThreadsDaemons;
    }

    public void setThreadsInheritContextClassLoaderOfInitializingThread(boolean inheritContextClassLoader) {
        this.inheritContextClassLoader = inheritContextClassLoader;
    }

    public boolean isThreadsInheritContextClassLoaderOfInitializingThread() {
        return inheritContextClassLoader;
    }

    /**
     * Accepted for configuration compatibility with {@link SimpleThreadPool}.
     * Virtual threads do not join the initializing thread's group.
     */
    public void setThreadsInheritGroupOfInitializingThread(boolean inheritThreadGroup) {
        this.inheritThreadGroup = inheritThreadGroup;
    }

    public boolean isThreadsInheritGroupOfInitializingThread() {
        return inheritThreadGroup;
    }

    public void setThreadNamePrefix(String threadNamePrefix) {
        this.threadNamePrefix = threadNamePrefix;
    }

    public String getThreadNamePrefix() {
        return threadNamePrefix;
    }
}

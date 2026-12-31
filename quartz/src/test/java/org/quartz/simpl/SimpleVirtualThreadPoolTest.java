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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.quartz.JobBuilder.newJob;
import static org.quartz.TriggerBuilder.newTrigger;

import java.lang.reflect.Method;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;
import org.quartz.SchedulerConfigException;
import org.quartz.impl.StdSchedulerFactory;

class SimpleVirtualThreadPoolTest {

    public static class CapturingJob implements Job {
        static CountDownLatch executed;
        static AtomicReference<Thread> jobThread;

        static void reset() {
            executed = new CountDownLatch(1);
            jobThread = new AtomicReference<>();
        }

        @Override
        public void execute(JobExecutionContext context) {
            jobThread.set(Thread.currentThread());
            executed.countDown();
        }
    }

    @Test
    void virtualThreadSupportMatchesRuntime() {
        boolean expected = Runtime.version().feature() >= 21;
        assertEquals(expected, SimpleVirtualThreadPool.isVirtualThreadSupported());
    }

    @Test
    void initializeFailsClearlyWhenVirtualThreadsAreUnavailable() {
        Assumptions.assumeFalse(SimpleVirtualThreadPool.isVirtualThreadSupported());

        SchedulerConfigException exception = assertThrows(
                SchedulerConfigException.class,
                () -> new SimpleVirtualThreadPool().initialize());
        assertTrue(exception.getMessage().contains("Java 21"));
    }

    @Test
    void schedulerConfigurationFailsClearlyWhenVirtualThreadsAreUnavailable() {
        Assumptions.assumeFalse(SimpleVirtualThreadPool.isVirtualThreadSupported());

        Properties properties = new Properties();
        properties.setProperty("org.quartz.scheduler.instanceName", "SimpleVirtualThreadPoolUnsupportedTest");
        properties.setProperty("org.quartz.threadPool.class", SimpleVirtualThreadPool.class.getName());
        properties.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");

        SchedulerConfigException exception = assertThrows(
                SchedulerConfigException.class,
                () -> new StdSchedulerFactory(properties).getScheduler());
        assertTrue(exception.getMessage().contains("Java 21"));
    }

    @Test
    void schedulerRunsJobOnVirtualThreadWhenConfigured() throws Exception {
        Assumptions.assumeTrue(SimpleVirtualThreadPool.isVirtualThreadSupported());
        CapturingJob.reset();

        Properties properties = new Properties();
        properties.setProperty("org.quartz.scheduler.instanceName", "SimpleVirtualThreadPoolTest");
        properties.setProperty("org.quartz.threadPool.class", SimpleVirtualThreadPool.class.getName());
        properties.setProperty("org.quartz.threadPool.threadCount", "4");
        properties.setProperty("org.quartz.threadPool.threadNamePrefix", "quartz-virtual");
        properties.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");

        Scheduler scheduler = new StdSchedulerFactory(properties).getScheduler();
        try {
            scheduler.scheduleJob(
                    newJob(CapturingJob.class).withIdentity("virtualJob").build(),
                    newTrigger().withIdentity("virtualTrigger").startNow().build());
            scheduler.start();

            assertTrue(CapturingJob.executed.await(5, TimeUnit.SECONDS));
            Thread jobThread = CapturingJob.jobThread.get();
            assertNotNull(jobThread);
            Method isVirtual = Thread.class.getMethod("isVirtual");
            assertEquals(Boolean.TRUE, isVirtual.invoke(jobThread));
            assertTrue(jobThread.getName().startsWith("quartz-virtual-"));
        } finally {
            scheduler.shutdown(true);
        }
    }

    @Test
    void shutdownWaitsForRunningJobWhenRequested() throws Exception {
        Assumptions.assumeTrue(SimpleVirtualThreadPool.isVirtualThreadSupported());
        SimpleVirtualThreadPool pool = new SimpleVirtualThreadPool();
        pool.initialize();

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();

        assertTrue(pool.runInThread(() -> {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                interrupted.set(true);
            } finally {
                finished.countDown();
            }
        }));
        assertTrue(started.await(5, TimeUnit.SECONDS));

        Thread shutdownThread = new Thread(() -> pool.shutdown(true));
        shutdownThread.start();
        Thread.sleep(100L);
        assertTrue(shutdownThread.isAlive());

        release.countDown();
        shutdownThread.join(5000L);
        assertFalse(shutdownThread.isAlive());
        assertTrue(finished.await(1, TimeUnit.SECONDS));
        assertFalse(interrupted.get());
    }

    @Test
    void shutdownWithoutWaitDoesNotInterruptRunningJob() throws Exception {
        Assumptions.assumeTrue(SimpleVirtualThreadPool.isVirtualThreadSupported());
        SimpleVirtualThreadPool pool = new SimpleVirtualThreadPool();
        pool.initialize();

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();

        assertTrue(pool.runInThread(() -> {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                interrupted.set(true);
            } finally {
                finished.countDown();
            }
        }));
        assertTrue(started.await(5, TimeUnit.SECONDS));

        pool.shutdown(false);
        Thread.sleep(100L);
        assertFalse(interrupted.get());

        release.countDown();
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        pool.shutdown(true);
    }

    @Test
    void threadCountLimitsConcurrentJobs() throws Exception {
        Assumptions.assumeTrue(SimpleVirtualThreadPool.isVirtualThreadSupported());
        SimpleVirtualThreadPool pool = new SimpleVirtualThreadPool();
        pool.setThreadCount(1);
        pool.initialize();
        try {
            assertEquals(1, pool.getPoolSize());

            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch finished = new CountDownLatch(1);

            assertTrue(pool.runInThread(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    finished.countDown();
                }
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));

            CountDownLatch waiting = new CountDownLatch(1);
            AtomicReference<Integer> availableAfterRelease = new AtomicReference<>();
            Thread waiter = new Thread(() -> {
                waiting.countDown();
                availableAfterRelease.set(pool.blockForAvailableThreads());
            });
            waiter.start();
            assertTrue(waiting.await(5, TimeUnit.SECONDS));
            Thread.sleep(100L);
            assertTrue(waiter.isAlive());

            release.countDown();
            waiter.join(5000L);
            assertFalse(waiter.isAlive());
            assertEquals(1, availableAfterRelease.get());
            assertTrue(finished.await(5, TimeUnit.SECONDS));
        } finally {
            pool.shutdown(true);
        }
    }
}

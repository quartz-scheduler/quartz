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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class SimpleThreadPoolTest {

    private static class PausingThreadPool extends SimpleThreadPool {
        final CountDownLatch workerStarted = new CountDownLatch(1);
        final CountDownLatch releaseWorker = new CountDownLatch(1);
        final CountDownLatch shutdownIssued = new CountDownLatch(1);

        @Override
        protected List<WorkerThread> createWorkerThreads(int createCount) {
            // Keep the pool's workers field pointing at this list, as the base
            // implementation does, but replace the worker with a controllable one.
            List<WorkerThread> result = super.createWorkerThreads(createCount);
            result.clear();
            for (int i = 0; i < createCount; i++) {
                WorkerThread worker = new WorkerThread(
                        this,
                        Thread.currentThread().getThreadGroup(),
                        "pausing-worker-" + i,
                        getThreadPriority(),
                        isMakeThreadsDaemons()) {
                    @Override
                    public void run() {
                        workerStarted.countDown();
                        try {
                            releaseWorker.await();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        super.run();
                    }

                    @Override
                    void shutdown() {
                        super.shutdown();
                        shutdownIssued.countDown();
                    }
                };
                result.add(worker);
            }
            return result;
        }
    }

    @Test
    void shutdownWaitsForRunnableAssignedBeforeWorkerLoopStarts() throws Exception {
        PausingThreadPool pool = new PausingThreadPool();
        pool.setThreadCount(1);
        pool.initialize();

        CountDownLatch ran = new CountDownLatch(1);
        Thread shutdownThread = new Thread(() -> pool.shutdown(true), "shutdown-test");
        shutdownThread.setDaemon(true);
        try {
            assertTrue(pool.workerStarted.await(5, TimeUnit.SECONDS));
            assertTrue(pool.runInThread(ran::countDown));

            shutdownThread.start();
            assertTrue(pool.shutdownIssued.await(5, TimeUnit.SECONDS));

            pool.releaseWorker.countDown();
            shutdownThread.join(5000L);

            assertFalse(shutdownThread.isAlive(), "shutdown(true) should not hang");
            assertTrue(ran.await(5, TimeUnit.SECONDS), "assigned runnable should still execute");
        } finally {
            pool.releaseWorker.countDown();
            pool.shutdown(true);
        }
    }
}

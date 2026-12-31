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
package org.quartz.core;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.quartz.SchedulerException;
import org.quartz.spi.JobStore;
import org.quartz.spi.ThreadExecutor;
import org.quartz.spi.ThreadPool;

class QuartzSchedulerThreadLifecycleTest {

    @Test
    void schedulerThreadStartsOnlyOnFirstStart() throws SchedulerException {
        QuartzSchedulerResources resources = new QuartzSchedulerResources();
        resources.setName("QuartzSchedulerThreadLifecycleTest");
        resources.setInstanceId("local");
        resources.setJobStore(mock(JobStore.class));
        resources.setThreadPool(mock(ThreadPool.class));

        ThreadExecutor threadExecutor = mock(ThreadExecutor.class);
        resources.setThreadExecutor(threadExecutor);

        QuartzScheduler scheduler = new QuartzScheduler(resources, 0L, 0L);
        try {
            verify(threadExecutor, never()).execute(any());

            scheduler.start();
            verify(threadExecutor, times(1)).execute(any());

            scheduler.standby();
            scheduler.start();
            verify(threadExecutor, times(1)).execute(any());
        } finally {
            scheduler.shutdown();
        }
    }
}

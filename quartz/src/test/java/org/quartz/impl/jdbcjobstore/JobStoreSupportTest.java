/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2026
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
package org.quartz.impl.jdbcjobstore;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.JobPersistenceException;
import org.quartz.TriggerKey;
import org.quartz.simpl.SimpleClassLoadHelper;
import org.quartz.spi.OperableTrigger;
import org.quartz.spi.SchedulerSignaler;

class JobStoreSupportTest {

    @Test
    void acquireNextTriggerSkipsTriggerWhoseJobNoLongerExists() throws Exception {
        TriggerKey triggerKey = TriggerKey.triggerKey("trigger", "group");
        JobKey jobKey = JobKey.jobKey("job", "group");

        DriverDelegate delegate = mock(DriverDelegate.class);
        when(delegate.selectTriggerToAcquire(any(Connection.class), anyLong(), anyLong(), anyInt()))
                .thenReturn(Collections.singletonList(triggerKey));

        OperableTrigger trigger = mock(OperableTrigger.class);
        when(trigger.getJobKey()).thenReturn(jobKey);

        TestJobStore store = new TestJobStore(delegate, trigger, null);
        store.initializeForTest();

        List<OperableTrigger> acquired = store.acquireNextTrigger(mock(Connection.class), 1000L, 1, 0L);

        assertTrue(acquired.isEmpty());
    }

    private static class TestJobStore extends JobStoreTX {

        private final DriverDelegate delegate;
        private final OperableTrigger trigger;
        private final JobDetail job;

        TestJobStore(DriverDelegate delegate, OperableTrigger trigger, JobDetail job) {
            this.delegate = delegate;
            this.trigger = trigger;
            this.job = job;
        }

        void initializeForTest() throws Exception {
            setDataSource("test");
            SchedulerSignaler signaler = mock(SchedulerSignaler.class);
            when(signaler.getCurrentTime()).thenReturn(new Date(1000L));
            initialize(new SimpleClassLoadHelper(), signaler);
        }

        @Override
        protected List<OperableTrigger> acquireNextTrigger(Connection conn, long noLaterThan, int maxCount, long timeWindow)
                throws JobPersistenceException {
            return super.acquireNextTrigger(conn, noLaterThan, maxCount, timeWindow);
        }

        @Override
        protected DriverDelegate getDelegate() {
            return delegate;
        }

        @Override
        protected OperableTrigger retrieveTrigger(Connection conn, TriggerKey key) {
            return trigger;
        }

        @Override
        protected JobDetail retrieveJob(Connection conn, JobKey key) {
            return job;
        }
    }
}

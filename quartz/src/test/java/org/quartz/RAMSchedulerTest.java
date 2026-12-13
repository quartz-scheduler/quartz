/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.quartz;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.quartz.JobBuilder.newJob;
import static org.quartz.JobKey.jobKey;
import static org.quartz.TriggerBuilder.newTrigger;
import static org.quartz.TriggerKey.triggerKey;

import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import org.quartz.impl.StdSchedulerFactory;
import org.quartz.simpl.RAMJobStore;
import org.quartz.spi.OperableTrigger;

public class RAMSchedulerTest extends AbstractSchedulerTest {

    @Override
    protected Scheduler createScheduler(String name, int threadPoolSize) throws SchedulerException {
        Properties config = new Properties();
        config.setProperty("org.quartz.scheduler.instanceName", name + "Scheduler");
        config.setProperty("org.quartz.scheduler.instanceId", "AUTO");
        config.setProperty("org.quartz.threadPool.threadCount", Integer.toString(threadPoolSize));
        config.setProperty("org.quartz.threadPool.class", "org.quartz.simpl.SimpleThreadPool");
        return new StdSchedulerFactory(config).getScheduler();
    }

    /**
     * A job store that can simulate, deterministically, the two ways
     * {@code unscheduleJob} can return {@code false} during
     * {@code deleteJob}: the trigger was already removed (e.g. a one-shot
     * trigger that fired and completed after {@code deleteJob} listed the
     * job's triggers), or the removal genuinely failed while the trigger
     * is still present.
     */
    public static class RacyTriggerJobStore extends RAMJobStore {

        static final AtomicBoolean VANISH_AFTER_LISTING = new AtomicBoolean();
        static final AtomicBoolean FAIL_NEXT_REMOVE = new AtomicBoolean();

        @Override
        public List<OperableTrigger> getTriggersForJob(JobKey jobKey) {
            List<OperableTrigger> triggers = super.getTriggersForJob(jobKey);
            if (VANISH_AFTER_LISTING.getAndSet(false)) {
                for (OperableTrigger trigger : triggers) {
                    super.removeTrigger(trigger.getKey());
                }
            }
            return triggers;
        }

        @Override
        public boolean removeTrigger(TriggerKey triggerKey) {
            if (FAIL_NEXT_REMOVE.getAndSet(false)) {
                return false;
            }
            return super.removeTrigger(triggerKey);
        }
    }

    private Scheduler createRacyScheduler(String name) throws SchedulerException {
        Properties config = new Properties();
        config.setProperty("org.quartz.scheduler.instanceName", name + "Scheduler");
        config.setProperty("org.quartz.scheduler.instanceId", "AUTO");
        config.setProperty("org.quartz.threadPool.threadCount", "2");
        config.setProperty("org.quartz.threadPool.class", "org.quartz.simpl.SimpleThreadPool");
        config.setProperty("org.quartz.jobStore.class", RacyTriggerJobStore.class.getName());
        return new StdSchedulerFactory(config).getScheduler();
    }

    @Test
    void testDeleteJobWhenTriggerCompletesDuringDelete() throws Exception {
        Scheduler sched = createRacyScheduler("testDeleteJobTriggerVanishes");
        try {
            sched.scheduleJob(
                    newJob(TestJob.class).withIdentity("j1").build(),
                    newTrigger().withIdentity("t1").startNow().build());

            // The trigger completes and is removed after deleteJob lists it
            // but before deleteJob unschedules it: the desired end state is
            // already reached, so deleteJob must not throw.
            RacyTriggerJobStore.VANISH_AFTER_LISTING.set(true);
            assertTrue(sched.deleteJob(jobKey("j1")));
            assertFalse(sched.checkExists(jobKey("j1")));
            assertFalse(sched.checkExists(triggerKey("t1")));
        } finally {
            RacyTriggerJobStore.VANISH_AFTER_LISTING.set(false);
            sched.shutdown(true);
        }
    }

    @Test
    void testDeleteJobStillThrowsWhenTriggerCannotBeUnscheduled() throws Exception {
        Scheduler sched = createRacyScheduler("testDeleteJobUnscheduleFails");
        try {
            sched.scheduleJob(
                    newJob(TestJob.class).withIdentity("j1").build(),
                    newTrigger().withIdentity("t1").startNow().build());

            // Unscheduling fails while the trigger is still present: that
            // is a genuine failure and must still be reported.
            RacyTriggerJobStore.FAIL_NEXT_REMOVE.set(true);
            assertThrows(SchedulerException.class, () -> sched.deleteJob(jobKey("j1")));
            assertTrue(sched.checkExists(triggerKey("t1")));
        } finally {
            RacyTriggerJobStore.FAIL_NEXT_REMOVE.set(false);
            sched.shutdown(true);
        }
    }
}

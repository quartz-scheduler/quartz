/*
 * Copyright IBM Corp. 2026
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
package org.quartz.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.Trigger.CompletedExecutionInstruction;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.quartz.impl.DirectSchedulerFactory;
import org.quartz.impl.jdbcjobstore.JdbcQuartzTestUtilities;
import org.quartz.impl.jdbcjobstore.JdbcQuartzTestUtilities.DatabaseType;
import org.quartz.impl.jdbcjobstore.JobStoreTX;
import org.quartz.listeners.JobListenerSupport;
import org.quartz.listeners.SchedulerListenerSupport;
import org.quartz.listeners.TriggerListenerSupport;
import org.quartz.simpl.RAMJobStore;
import org.quartz.simpl.SimpleThreadPool;
import org.quartz.spi.JobStore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A listener that throws an exception must not leave a job blocked that
 * disallows concurrent execution.
 */
class ListenerExceptionTest {

    private static final String DATABASE = "ListenerExceptionTest";

    private static final JobKey JOB_KEY = new JobKey("job");

    private static final TriggerKey TRIGGER_KEY = new TriggerKey("trigger");

    enum Callback {
        TRIGGER_FIRED(false),
        VETO_JOB_EXECUTION(false),
        JOB_TO_BE_EXECUTED(false),
        JOB_WAS_EXECUTED(true),
        TRIGGER_COMPLETE(true);

        final boolean afterExecution;

        Callback(boolean afterExecution) {
            this.afterExecution = afterExecution;
        }
    }

    private static CountDownLatch executions;

    private static AtomicInteger executionCount;

    @DisallowConcurrentExecution
    public static class NonConcurrentJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
            executionCount.incrementAndGet();
            executions.countDown();
        }
    }

    private Scheduler scheduler;

    @AfterEach
    void shutdown() throws Exception {
        if (scheduler != null) {
            scheduler.shutdown(true);
        }
    }

    @ParameterizedTest
    @EnumSource(Callback.class)
    void jobKeepsRunningWithRAMJobStore(Callback failing) throws Exception {
        assertJobKeepsRunning(new RAMJobStore(), failing);
    }

    @ParameterizedTest
    @EnumSource(Callback.class)
    void jobKeepsRunningWithJdbcJobStore(Callback failing) throws Exception {
        JdbcQuartzTestUtilities.createDatabase(DATABASE, DatabaseType.DERBY);
        try {
            JobStoreTX jobStore = new JobStoreTX();
            jobStore.setDataSource(DATABASE);
            jobStore.setInstanceId("SINGLE_NODE_TEST");
            jobStore.setInstanceName(DATABASE);
            assertJobKeepsRunning(jobStore, failing);
        } finally {
            shutdown();
            scheduler = null;
            JdbcQuartzTestUtilities.destroyDatabase(DATABASE, DatabaseType.DERBY);
        }
    }

    @ParameterizedTest
    @EnumSource(Callback.class)
    void oneShotTriggerIsFinalized(Callback failing) throws Exception {
        createScheduler(new RAMJobStore(), failing);
        CountDownLatch finalized = new CountDownLatch(1);
        scheduler.getListenerManager().addSchedulerListener(new SchedulerListenerSupport() {
            @Override
            public void triggerFinalized(Trigger trigger) {
                finalized.countDown();
            }
        });
        scheduler.scheduleJob(JobBuilder.newJob(NonConcurrentJob.class).withIdentity(JOB_KEY).build(),
                TriggerBuilder.newTrigger().withIdentity(TRIGGER_KEY).startNow().build());
        scheduler.start();

        assertTrue(finalized.await(10, TimeUnit.SECONDS), "trigger was not finalized");
        scheduler.shutdown(true);
        assertEquals(failing.afterExecution ? 1 : 0, executionCount.get());
    }

    private void assertJobKeepsRunning(JobStore jobStore, Callback failing) throws Exception {
        createScheduler(jobStore, failing);
        scheduler.scheduleJob(JobBuilder.newJob(NonConcurrentJob.class).withIdentity(JOB_KEY).build(),
                TriggerBuilder.newTrigger().withIdentity(TRIGGER_KEY).startNow()
                        .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                                .withIntervalInMilliseconds(100).repeatForever())
                        .build());
        scheduler.start();

        assertTrue(executions.await(10, TimeUnit.SECONDS),
                "job stopped running, trigger state is " + scheduler.getTriggerState(TRIGGER_KEY));
    }

    private void createScheduler(JobStore jobStore, Callback failing) throws Exception {
        executions = new CountDownLatch(3);
        executionCount = new AtomicInteger();
        DirectSchedulerFactory factory = DirectSchedulerFactory.getInstance();
        factory.createScheduler(new SimpleThreadPool(2, Thread.NORM_PRIORITY), jobStore);
        scheduler = factory.getScheduler();

        AtomicBoolean thrown = new AtomicBoolean();
        scheduler.getListenerManager().addTriggerListener(new TriggerListenerSupport() {
            @Override
            public String getName() {
                return "trigger listener";
            }

            @Override
            public void triggerFired(Trigger trigger, JobExecutionContext context) {
                throwOnce(failing, Callback.TRIGGER_FIRED, thrown);
            }

            @Override
            public boolean vetoJobExecution(Trigger trigger, JobExecutionContext context) {
                throwOnce(failing, Callback.VETO_JOB_EXECUTION, thrown);
                return false;
            }

            @Override
            public void triggerComplete(Trigger trigger, JobExecutionContext context,
                    CompletedExecutionInstruction instruction) {
                throwOnce(failing, Callback.TRIGGER_COMPLETE, thrown);
            }
        });
        scheduler.getListenerManager().addJobListener(new JobListenerSupport() {
            @Override
            public String getName() {
                return "job listener";
            }

            @Override
            public void jobToBeExecuted(JobExecutionContext context) {
                throwOnce(failing, Callback.JOB_TO_BE_EXECUTED, thrown);
            }

            @Override
            public void jobWasExecuted(JobExecutionContext context, JobExecutionException jobException) {
                throwOnce(failing, Callback.JOB_WAS_EXECUTED, thrown);
            }
        });
    }

    private static void throwOnce(Callback failing, Callback current, AtomicBoolean thrown) {
        if (failing == current && thrown.compareAndSet(false, true)) {
            throw new IllegalStateException("failing listener: " + current);
        }
    }
}

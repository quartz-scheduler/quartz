/*
 * Copyright IBM Corp. 2027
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.quartz.JobBuilder.newJob;
import static org.quartz.TriggerBuilder.newTrigger;

import java.lang.management.ManagementFactory;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.management.JMX;
import javax.management.ObjectName;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.quartz.Job;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerConfigException;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.Trigger.TriggerState;
import org.quartz.TriggerKey;
import org.quartz.core.jmx.QuartzSchedulerMBean;
import org.quartz.impl.StdSchedulerFactory;
import org.quartz.impl.jdbcjobstore.JdbcQuartzTestUtilities;
import org.quartz.impl.jdbcjobstore.JdbcQuartzTestUtilities.DatabaseType;
import org.quartz.listeners.SchedulerListenerSupport;

/**
 * Tests the optional list of job classes that a scheduler may store and run.
 */
class AllowedJobClassesTest {

    private static final String DB_NAME = "AllowedJobClassesTestDatabase";

    private static final JobKey JOB_KEY = new JobKey("job");

    private static final TriggerKey TRIGGER_KEY = new TriggerKey("trigger");

    private static volatile CountDownLatch executed;

    private Scheduler scheduler;

    @BeforeEach
    void setUp() {
        executed = new CountDownLatch(1);
    }

    @AfterEach
    void tearDown() throws SchedulerException {
        if (scheduler != null) {
            scheduler.shutdown(true);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "java.util.Map                  | true",
        "java.util.Map$Entry            | false",
        "java.util.*                    | true",
        "java.**                        | true",
        "java.util.**                   | true",
        "com.myapp.Job , java.util.Map  | true",
        "java.*                         | false",
        "java.ut.**                     | false",
        "java.util.Ma                   | false",
        "java.util.Map.*                | false",
        "java.util.concurrent.**        | false",
        "map                            | false",
    })
    void testMatching(String list, boolean allowed) {
        assertEquals(allowed, new AllowedJobClasses(list).isAllowed(Map.class));
    }

    @ParameterizedTest
    @ValueSource(strings = { ",", "*", "**", ".*", "com.myapp.*Job", "com.*.jobs.*", "com.myapp*", "com.myapp.***", "!*" })
    void testInvalidListIsRefused(String list) {
        Properties props = properties(list);

        assertThrows(SchedulerConfigException.class, () -> new StdSchedulerFactory(props).getScheduler());
    }

    @Test
    void testAllowedJobIsStoredAndRun() throws Exception {
        scheduler = new StdSchedulerFactory(properties(AllowedJob.class.getName())).getScheduler();
        scheduler.start();

        scheduler.scheduleJob(job(AllowedJob.class), trigger());

        assertTrue(executed.await(30, TimeUnit.SECONDS));
    }

    @Test
    void testJobClassesAreNotLimitedByDefault() throws Exception {
        scheduler = new StdSchedulerFactory(properties(null)).getScheduler();
        scheduler.start();

        scheduler.scheduleJob(job(OtherJob.class), trigger());

        assertTrue(executed.await(30, TimeUnit.SECONDS));
    }

    @Test
    void testOtherJobIsNotStored() throws Exception {
        scheduler = new StdSchedulerFactory(properties(AllowedJob.class.getName())).getScheduler();
        JobDetail other = job(OtherJob.class);
        Map<JobDetail, Set<? extends Trigger>> jobs = new LinkedHashMap<>();
        jobs.put(newJob(AllowedJob.class).withIdentity("allowed").storeDurably().build(), null);
        jobs.put(other, Collections.singleton(trigger()));

        assertThrows(SchedulerException.class, () -> scheduler.addJob(other, false));
        assertThrows(SchedulerException.class, () -> scheduler.addJob(other, false, true));
        assertThrows(SchedulerException.class, () -> scheduler.scheduleJob(other, trigger()));
        assertThrows(SchedulerException.class,
                () -> scheduler.scheduleJob(other, Collections.singleton(trigger()), false));
        assertThrows(SchedulerException.class, () -> scheduler.scheduleJobs(jobs, false));

        assertEquals(0, scheduler.getMetaData().getNumberOfJobsExecuted());
        assertFalse(scheduler.checkExists(JOB_KEY));
        assertFalse(scheduler.checkExists(new JobKey("allowed")));
    }

    @Test
    void testRefusedJobFromJmxDoesNotRemoveTheStoredJob() throws Exception {
        Properties props = properties(AllowedJob.class.getName());
        props.setProperty(StdSchedulerFactory.PROP_SCHED_JMX_EXPORT, "true");
        scheduler = new StdSchedulerFactory(props).getScheduler();
        scheduler.addJob(job(AllowedJob.class), false);
        QuartzSchedulerMBean bean = JMX.newMBeanProxy(ManagementFactory.getPlatformMBeanServer(),
                new ObjectName(QuartzSchedulerResources.generateJMXObjectName(
                        scheduler.getSchedulerName(), scheduler.getSchedulerInstanceId())),
                QuartzSchedulerMBean.class);
        Map<String, Object> jobInfo = new HashMap<>();
        jobInfo.put("jobDetailClass", "org.quartz.impl.JobDetailImpl");
        jobInfo.put("jobClass", OtherJob.class.getName());
        jobInfo.put("name", JOB_KEY.getName());
        jobInfo.put("group", JOB_KEY.getGroup());
        Map<String, Object> triggerInfo = new HashMap<>();
        triggerInfo.put("triggerClass", "org.quartz.impl.triggers.SimpleTriggerImpl");
        triggerInfo.put("name", TRIGGER_KEY.getName());
        triggerInfo.put("group", TRIGGER_KEY.getGroup());

        Exception e = assertThrows(Exception.class, () -> bean.scheduleJob(jobInfo, triggerInfo));

        assertTrue(e.getMessage().contains("allowed job classes"), e::getMessage);
        assertEquals(AllowedJob.class, scheduler.getJobDetail(JOB_KEY).getJobClass());
    }

    @Test
    void testOtherJobInTheDatabaseIsNotRun() throws Exception {
        JdbcQuartzTestUtilities.createDatabase(DB_NAME, DatabaseType.DERBY);
        try {
            scheduler = new StdSchedulerFactory(jdbcProperties(null)).getScheduler();
            scheduler.scheduleJob(job(OtherJob.class), trigger());
            scheduler.shutdown(true);

            scheduler = new StdSchedulerFactory(jdbcProperties(AllowedJob.class.getName())).getScheduler();
            CountDownLatch refused = new CountDownLatch(1);
            scheduler.getListenerManager().addSchedulerListener(new SchedulerListenerSupport() {
                @Override
                public void schedulerError(String msg, SchedulerException cause) {
                    if (cause.getMessage().contains(OtherJob.class.getName())) {
                        refused.countDown();
                    }
                }
            });
            scheduler.start();

            assertTrue(refused.await(30, TimeUnit.SECONDS));
            for (int i = 0; i < 300 && scheduler.getTriggerState(TRIGGER_KEY) != TriggerState.ERROR; i++) {
                Thread.sleep(100);
            }
            assertEquals(TriggerState.ERROR, scheduler.getTriggerState(TRIGGER_KEY));
            assertEquals(1, executed.getCount());
        } finally {
            scheduler.shutdown(true);
            scheduler = null;
            JdbcQuartzTestUtilities.destroyDatabase(DB_NAME, DatabaseType.DERBY);
        }
    }

    private static JobDetail job(Class<? extends Job> jobClass) {
        return newJob(jobClass).withIdentity(JOB_KEY).storeDurably().build();
    }

    private static Trigger trigger() {
        return newTrigger().withIdentity(TRIGGER_KEY).build();
    }

    private static Properties properties(String allowed) {
        Properties props = new Properties();
        props.setProperty(StdSchedulerFactory.PROP_SCHED_INSTANCE_NAME, "AllowedJobClassesTest");
        props.setProperty("org.quartz.threadPool.threadCount", "1");
        if (allowed != null) {
            props.setProperty(StdSchedulerFactory.PROP_SCHED_ALLOWED_JOB_CLASSES, allowed);
        }
        return props;
    }

    private static Properties jdbcProperties(String allowed) {
        Properties props = properties(allowed);
        props.setProperty("org.quartz.jobStore.class", "org.quartz.impl.jdbcjobstore.JobStoreTX");
        props.setProperty("org.quartz.jobStore.driverDelegateClass", DatabaseType.DERBY.getDelegateClassName());
        props.setProperty("org.quartz.jobStore.dataSource", DB_NAME);
        return props;
    }

    public static class AllowedJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
            executed.countDown();
        }
    }

    public static class OtherJob extends AllowedJob {
    }
}

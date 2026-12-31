/* 
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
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
package org.quartz;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.quartz.DailyTimeIntervalScheduleBuilder.MONDAY_THROUGH_FRIDAY;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.quartz.Trigger.TriggerState;
import org.quartz.impl.JobDetailImpl;
import org.quartz.impl.calendar.AnnualCalendar;
import org.quartz.impl.jdbcjobstore.JobStoreSupport;
import org.quartz.impl.matchers.GroupMatcher;
import org.quartz.impl.triggers.CronTriggerImpl;
import org.quartz.impl.triggers.SimpleTriggerImpl;
import org.quartz.simpl.CascadingClassLoadHelper;
import org.quartz.spi.ClassLoadHelper;
import org.quartz.spi.JobStore;
import org.quartz.spi.OperableTrigger;
import org.quartz.spi.SchedulerSignaler;
import org.quartz.spi.TriggerFiredBundle;
import org.quartz.spi.TriggerFiredResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInfo;


/**
 * Unit test for JobStores.  These tests were submitted by Johannes Zillmann
 * as part of issue QUARTZ-306.
 */
public abstract class AbstractJobStoreTest  {
    private JobStore fJobStore;
    private JobDetailImpl fJobDetail;
    private SampleSignaler fSignaler;
    private TestInfo testInfo;

    @SuppressWarnings("deprecation")
    @BeforeEach
    protected void setUp(TestInfo testInfo) throws Exception {
        this.testInfo = testInfo;
        this.fSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();
        this.fJobStore = createJobStore("AbstractJobStoreTest");
        this.fJobStore.initialize(loadHelper, this.fSignaler);
        this.fJobStore.schedulerStarted();

        this.fJobDetail = new JobDetailImpl("job1", "jobGroup1", MyJob.class);
        this.fJobDetail.setDurability(true);
        this.fJobStore.storeJob(this.fJobDetail, false);
    }

    @AfterEach
    protected void tearDown() {
        if (fJobStore instanceof JobStoreSupport) {
            //default to false
            ((JobStoreSupport) fJobStore).setUseEnhancedStatements(false);
        }
        destroyJobStore("AbstractJobStoreTest");
    }

    /**
     * Creates a jobstore using the method name
     * @return the jobstore
     */
    protected JobStore createJobStore() {
        return createJobStore(testInfo.getTestMethod().map(Method::getName)
            .orElseGet(testInfo::getDisplayName).replace(" ", "_"));
    }

    protected abstract JobStore createJobStore(String name);

    protected abstract void destroyJobStore(String name);

    protected abstract Map<String, ? extends JobStore> stores();

    protected void applyMisfires(JobStore jobStore, long noLaterThan) throws Exception {
        jobStore.acquireNextTriggers(noLaterThan, 1, 0L);
    }

    @Test
    void testMisfireUsesSchedulingTimeFromSignaler() throws Exception {
        Date triggerTime = new Date(System.currentTimeMillis() + 86_400_000L);
        Date schedulingTime = new Date(triggerTime.getTime() + 300_000L);
        OperableTrigger trigger = new SimpleTriggerImpl(
                "brokerMisfire", "triggerGroup1", this.fJobDetail.getName(),
                this.fJobDetail.getGroup(), triggerTime, null, 0, 0L);
        trigger.setMisfireInstruction(SimpleTrigger.MISFIRE_INSTRUCTION_FIRE_NOW);
        trigger.computeFirstFireTime(null);
        this.fJobStore.storeTrigger(trigger, false);

        this.fSignaler.setCurrentTime(schedulingTime);

        applyMisfires(this.fJobStore, schedulingTime.getTime() + 1_000L);

        assertEquals(schedulingTime,
                this.fJobStore.retrieveTrigger(trigger.getKey()).getNextFireTime());
    }

    @SuppressWarnings("deprecation")
    @Test
    void testAcquireNextTrigger() throws Exception {
    	
    	Date baseFireTimeDate = DateBuilder.evenMinuteDateAfterNow();
    	long baseFireTime = baseFireTimeDate.getTime();
    	
        OperableTrigger trigger1 = 
            new SimpleTriggerImpl("trigger1", "triggerGroup1", this.fJobDetail.getName(), 
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 200000), 
                    new Date(baseFireTime + 200000), 2, 2000);
        OperableTrigger trigger2 = 
            new SimpleTriggerImpl("trigger2", "triggerGroup1", this.fJobDetail.getName(), 
                    this.fJobDetail.getGroup(), new Date(baseFireTime +  50000),
                    new Date(baseFireTime + 200000), 2, 2000);
        OperableTrigger trigger3 = 
            new SimpleTriggerImpl("trigger1", "triggerGroup2", this.fJobDetail.getName(), 
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 100000), 
                    new Date(baseFireTime + 200000), 2, 2000);

        trigger1.computeFirstFireTime(null);
        trigger2.computeFirstFireTime(null);
        trigger3.computeFirstFireTime(null);
        this.fJobStore.storeTrigger(trigger1, false);
        this.fJobStore.storeTrigger(trigger2, false);
        this.fJobStore.storeTrigger(trigger3, false);
        
        long firstFireTime = new Date(trigger1.getNextFireTime().getTime()).getTime();

        assertTrue(this.fJobStore.acquireNextTriggers(10, 1, 0L).isEmpty());
        assertEquals(
            trigger2.getKey(), 
            this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 1, 0L).get(0).getKey());
        assertEquals(
            trigger3.getKey(), 
            this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 1, 0L).get(0).getKey());
        assertEquals(
            trigger1.getKey(), 
            this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 1, 0L).get(0).getKey());
        assertTrue(
            this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 1, 0L).isEmpty());


        // release trigger3
        this.fJobStore.releaseAcquiredTrigger(trigger3);
        assertEquals(
            trigger3, 
            this.fJobStore.acquireNextTriggers(new Date(trigger1.getNextFireTime().getTime()).getTime() + 10000, 1, 1L).get(0));
    }

    @SuppressWarnings("deprecation")
    @Test
    void testAcquireNextTriggerBatch() throws Exception {
    	
    	long baseFireTime = System.currentTimeMillis() - 1000;
    	
        OperableTrigger early =
            new SimpleTriggerImpl("early", "triggerGroup1", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime),
                    new Date(baseFireTime + 5), 2, 2000);
        OperableTrigger trigger1 =
            new SimpleTriggerImpl("trigger1", "triggerGroup1", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 200000),
                    new Date(baseFireTime + 200005), 2, 2000);
        OperableTrigger trigger2 =
            new SimpleTriggerImpl("trigger2", "triggerGroup1", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 210000),
                    new Date(baseFireTime + 210005), 2, 2000);
        OperableTrigger trigger3 =
            new SimpleTriggerImpl("trigger3", "triggerGroup1", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 220000),
                    new Date(baseFireTime + 220005), 2, 2000);
        OperableTrigger trigger4 =
            new SimpleTriggerImpl("trigger4", "triggerGroup1", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 230000),
                    new Date(baseFireTime + 230005), 2, 2000);

        OperableTrigger trigger10 =
            new SimpleTriggerImpl("trigger10", "triggerGroup2", this.fJobDetail.getName(),
                    this.fJobDetail.getGroup(), new Date(baseFireTime + 500000),
                    new Date(baseFireTime + 700000), 2, 2000);

        early.computeFirstFireTime(null);
        early.setMisfireInstruction(Trigger.MISFIRE_INSTRUCTION_IGNORE_MISFIRE_POLICY);
        trigger1.computeFirstFireTime(null);
        trigger2.computeFirstFireTime(null);
        trigger3.computeFirstFireTime(null);
        trigger4.computeFirstFireTime(null);
        trigger10.computeFirstFireTime(null);
        this.fJobStore.storeTrigger(early, false);
        this.fJobStore.storeTrigger(trigger1, false);
        this.fJobStore.storeTrigger(trigger2, false);
        this.fJobStore.storeTrigger(trigger3, false);
        this.fJobStore.storeTrigger(trigger4, false);
        this.fJobStore.storeTrigger(trigger10, false);
        
        long firstFireTime = new Date(trigger1.getNextFireTime().getTime()).getTime();

        List<OperableTrigger> acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 4, 1000L);
        assertEquals(1, acquiredTriggers.size());
        assertEquals(early.getKey(), acquiredTriggers.get(0).getKey());
        this.fJobStore.releaseAcquiredTrigger(early);

        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 4, 205000);
        assertEquals(2, acquiredTriggers.size());
        assertEquals(early.getKey(), acquiredTriggers.get(0).getKey());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(1).getKey());
        this.fJobStore.releaseAcquiredTrigger(early);
        this.fJobStore.releaseAcquiredTrigger(trigger1);
        
        this.fJobStore.removeTrigger(early.getKey());
        
        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 5, 100000L);
        assertEquals(4, acquiredTriggers.size());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(0).getKey());
        assertEquals(trigger2.getKey(), acquiredTriggers.get(1).getKey());
        assertEquals(trigger3.getKey(), acquiredTriggers.get(2).getKey());
        assertEquals(trigger4.getKey(), acquiredTriggers.get(3).getKey());
        this.fJobStore.releaseAcquiredTrigger(trigger1);
        this.fJobStore.releaseAcquiredTrigger(trigger2);
        this.fJobStore.releaseAcquiredTrigger(trigger3);
        this.fJobStore.releaseAcquiredTrigger(trigger4);

        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 10000, 6, 100000L);
        assertEquals(4, acquiredTriggers.size());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(0).getKey());
        assertEquals(trigger2.getKey(), acquiredTriggers.get(1).getKey());
        assertEquals(trigger3.getKey(), acquiredTriggers.get(2).getKey());
        assertEquals(trigger4.getKey(), acquiredTriggers.get(3).getKey());
        this.fJobStore.releaseAcquiredTrigger(trigger1);
        this.fJobStore.releaseAcquiredTrigger(trigger2);
        this.fJobStore.releaseAcquiredTrigger(trigger3);
        this.fJobStore.releaseAcquiredTrigger(trigger4);

        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 1, 5, 0L);
        assertEquals(1, acquiredTriggers.size());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(0).getKey());
        this.fJobStore.releaseAcquiredTrigger(trigger1);

        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 250, 5, 19999L);
        assertEquals(2, acquiredTriggers.size());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(0).getKey());
        assertEquals(trigger2.getKey(), acquiredTriggers.get(1).getKey());
        this.fJobStore.releaseAcquiredTrigger(trigger1);
        this.fJobStore.releaseAcquiredTrigger(trigger2);
        this.fJobStore.releaseAcquiredTrigger(trigger3);
        
        acquiredTriggers = this.fJobStore.acquireNextTriggers(firstFireTime + 150, 5, 5000L);
        assertEquals(1, acquiredTriggers.size());
        assertEquals(trigger1.getKey(), acquiredTriggers.get(0).getKey());
        this.fJobStore.releaseAcquiredTrigger(trigger1);
    }

    @SuppressWarnings("deprecation")
    @Test
    void testTriggerStates() throws Exception {
        OperableTrigger trigger = 
            new SimpleTriggerImpl("trigger1", "triggerGroup1", this.fJobDetail.getName(), this.fJobDetail.getGroup(), 
                    new Date(System.currentTimeMillis() + 100000), new Date(System.currentTimeMillis() + 200000), 2, 2000);
        trigger.computeFirstFireTime(null);
        assertEquals(TriggerState.NONE, this.fJobStore.getTriggerState(trigger.getKey()));
        this.fJobStore.storeTrigger(trigger, false);
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(trigger.getKey()));
    
        this.fJobStore.pauseTrigger(trigger.getKey());
        assertEquals(TriggerState.PAUSED, this.fJobStore.getTriggerState(trigger.getKey()));
    
        this.fJobStore.resumeTrigger(trigger.getKey());
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(trigger.getKey()));
    
        trigger = this.fJobStore.acquireNextTriggers(
                new Date(trigger.getNextFireTime().getTime()).getTime() + 10000, 1, 1L).get(0);
        assertNotNull(trigger);
        this.fJobStore.releaseAcquiredTrigger(trigger);
        trigger=this.fJobStore.acquireNextTriggers(
                new Date(trigger.getNextFireTime().getTime()).getTime() + 10000, 1, 1L).get(0);
        assertNotNull(trigger);
        assertTrue(this.fJobStore.acquireNextTriggers(
                new Date(trigger.getNextFireTime().getTime()).getTime() + 10000, 1, 1L).isEmpty());
    }

    // See: http://jira.opensymphony.com/browse/QUARTZ-606
    @SuppressWarnings("deprecation")
    @Disabled
    @Test
    void testStoreTriggerReplacesTrigger() throws Exception {

        String jobName = "StoreTriggerReplacesTrigger";
        String jobGroup = "StoreTriggerReplacesTriggerGroup";
        JobDetailImpl detail = new JobDetailImpl(jobName, jobGroup, MyJob.class);
        fJobStore.storeJob(detail, false);
 
        String trName = "StoreTriggerReplacesTrigger";
        String trGroup = "StoreTriggerReplacesTriggerGroup";
        OperableTrigger tr = new SimpleTriggerImpl(trName ,trGroup, new Date());
        tr.setJobKey(new JobKey(jobName, jobGroup));
        tr.setCalendarName(null);
 
        fJobStore.storeTrigger(tr, false);
        assertEquals(tr,fJobStore.retrieveTrigger(tr.getKey()));
 
        try {
            fJobStore.storeTrigger(tr, false);
            fail("an attempt to store duplicate trigger succeeded");
        } catch(ObjectAlreadyExistsException oaee) {
            // expected
        }

        tr.setCalendarName("QQ");
        fJobStore.storeTrigger(tr, true); //fails here
        assertEquals(tr, fJobStore.retrieveTrigger(tr.getKey()));
        assertEquals( "StoreJob doesn't replace triggers", "QQ", fJobStore.retrieveTrigger(tr.getKey()).getCalendarName());
    }

    @SuppressWarnings("deprecation")
    @Test
    void testPauseJobGroupPausesNewJob() throws Exception {
    	// Pausing job groups in JDBCJobStore is broken, see QTZ-208
    	if (fJobStore instanceof JobStoreSupport)
    		return;
    	
    	final String jobName1 = "PauseJobGroupPausesNewJob";
    	final String jobName2 = "PauseJobGroupPausesNewJob2";
    	final String jobGroup = "PauseJobGroupPausesNewJobGroup";
    
    	JobDetailImpl detail = new JobDetailImpl(jobName1, jobGroup, MyJob.class);
    	detail.setDurability(true);
    	fJobStore.storeJob(detail, false);
    	fJobStore.pauseJobs(GroupMatcher.jobGroupEquals(jobGroup));
    
    	detail = new JobDetailImpl(jobName2, jobGroup, MyJob.class);
    	detail.setDurability(true);
    	fJobStore.storeJob(detail, false);
    
    	String trName = "PauseJobGroupPausesNewJobTrigger";
    	String trGroup = "PauseJobGroupPausesNewJobTriggerGroup";
    	OperableTrigger tr = new SimpleTriggerImpl(trName, trGroup, new Date());
        tr.setJobKey(new JobKey(jobName2, jobGroup));
    	fJobStore.storeTrigger(tr, false);
    	assertEquals(TriggerState.PAUSED, fJobStore.getTriggerState(tr.getKey()));
    }
    
    @Test
    void testStoreAndRetrieveJobs() throws Exception {
        SchedulerSignaler schedSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();

        JobStore store = createJobStore("testStoreAndRetrieveJobs");
        store.initialize(loadHelper, schedSignaler);
		
		// Store jobs.
		for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
			JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i, group).build();
			store.storeJob(job, false);
		}
		// Retrieve jobs.
		for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
			JobKey jobKey = JobKey.jobKey("job" + i, group);
			JobDetail storedJob = store.retrieveJob(jobKey);
			assertEquals(jobKey, storedJob.getKey());
		}
        // Retrieve by group
        assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals("a")).size(), "Wrong number of jobs in group 'a'");
        assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals("b")).size(), "Wrong number of jobs in group 'b'");
    }

    @Test
    void testStoreAndRetrieveJobsGroups() throws Exception {
        SchedulerSignaler schedSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();

        JobStore store = createJobStore("testStoreAndRetrieveJobsGroups");
        store.initialize(loadHelper, schedSignaler);

        List<JobDetail> expectedJobs = new ArrayList<>(10);
        // these will NOT be in order because of hashmap
        // Store jobs.
        for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
            JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i, group).build();
            store.storeJob(job, false);
            expectedJobs.add(job);
        }
        List<JobKey> expectedKey = expectedJobs.stream().map(JobDetail::getKey).collect(Collectors.toList());
        List<JobDetail> actual = store.getJobDetails(GroupMatcher.anyGroup());
        Set<JobKey> jobKeys = actual.stream().map(JobDetail::getKey).collect(Collectors.toSet());
        // Retrieve jobs.
        for (int i=0; i < 10; i++) {
            assertTrue(jobKeys.contains(actual.get(i).getKey()));
            //assertEquals(expectedJobs.get(i).getKey(), actual.get(i).getKey(), "Job does not matche expected");
        }

        List<JobDetail> listA = store.getJobDetails(GroupMatcher.jobGroupEquals("a"));
        jobKeys = listA.stream().map(JobDetail::getKey).collect(Collectors.toSet());
        assertEquals(5, listA.size(), "Wrong number of jobs in group 'a'");
        for (int i=0; i < 5; i++) {
            assertTrue(jobKeys.contains(expectedKey.get(i)));
        }
        List<JobDetail> listB = store.getJobDetails(GroupMatcher.jobGroupEquals("b"));
        jobKeys = listB.stream().map(JobDetail::getKey).collect(Collectors.toSet());

        // Retrieve by group
        assertEquals(5, listB.size(), "Wrong number of jobs in group 'b'");
        for (int i=5; i < 10; i++) {
            assertTrue(jobKeys.contains(expectedKey.get(i)));
        }
    }

    private JobStore createVariedTriggers() throws JobPersistenceException, SchedulerConfigException{
        SchedulerSignaler schedSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();

        JobStore store = createJobStore();
        store.initialize(loadHelper, schedSignaler);

        // Store jobs and triggers.
        for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
            JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i, group).build();
            store.storeJob(job, true);
            Trigger trigger;
            if (i == 0 || i == 5) {
                trigger = TriggerBuilder.newTrigger()
                    .withIdentity("job" + i, group)
                    .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule().withIntervalInDays(1))
                    .forJob(job)
                    .build();
            } else if (i == 1 || i == 6) {
                trigger = TriggerBuilder.newTrigger()
                    .withIdentity("job" + i, group)
                    .withSchedule(CronScheduleBuilder.cronSchedule("0 0 12 * * ?"))
                    .forJob(job)
                    .build();
            } else if (i == 2 || i == 7) {
                trigger = TriggerBuilder.newTrigger()
                    .withIdentity("job" + i, group)
                    .withSchedule(DailyTimeIntervalScheduleBuilder.dailyTimeIntervalSchedule()
                        .startingDailyAt(TimeOfDay.hourAndMinuteOfDay(9, 0))
                        .endingDailyAt(TimeOfDay.hourAndMinuteOfDay(17, 0))
                        .onDaysOfTheWeek(MONDAY_THROUGH_FRIDAY)
                        .withIntervalInHours(1))
                    .forJob(job)
                    .build();
            } else if (i == 3 || i  == 8){
                trigger = TriggerBuilder.newTrigger()
                    .withIdentity("job" + i, group)
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withIntervalInMinutes(15).repeatForever())
                    .forJob(job)
                    .build();
            } else {
                continue;
            }
            store.storeTrigger((OperableTrigger)trigger, true);
        }
        return store;
    }

    @Test
    void testStoreAndRetrieveTriggers() throws Exception {
        SchedulerSignaler schedSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();

        JobStore store = createJobStore();
        store.initialize(loadHelper, schedSignaler);

        // Store jobs and triggers.
        for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
            JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i, group).build();
            store.storeJob(job, true);
            SimpleScheduleBuilder schedule = SimpleScheduleBuilder.simpleSchedule();
            Trigger trigger = TriggerBuilder.newTrigger().withIdentity("job" + i, group).withSchedule(schedule).forJob(job).build();
            store.storeTrigger((OperableTrigger)trigger, true);
        }
        // Retrieve job and trigger.
        for (int i=0; i < 10; i++) {
            String group =  i < 5 ? "a" : "b";
            JobKey jobKey = JobKey.jobKey("job" + i, group);
            JobDetail storedJob = store.retrieveJob(jobKey);
            assertEquals(jobKey, storedJob.getKey());

            TriggerKey triggerKey = TriggerKey.triggerKey("job" + i, group);
            Trigger storedTrigger = store.retrieveTrigger(triggerKey);
            assertEquals(triggerKey, storedTrigger.getKey());
        }
        // Retrieve by group
        assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals("a")).size(), "Wrong number of jobs in group 'a'");
        assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals("b")).size(), "Wrong number of jobs in group 'b'");
    }

    @TestFactory
    Stream<DynamicTest> testEnhancedTriggerAndJobMatchers() throws Exception {
        final JobStore store = createVariedTriggers();
        final String A_GROUP = "a";
        final String B_GROUP = "b";
        return Stream.of(
            dynamicTest("Get Group Jobs Enhanced", () -> {
                assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals(A_GROUP)).size(),
                    "Wrong number of jobs in group: " + A_GROUP);
                assertEquals(5, store.getJobKeys(GroupMatcher.jobGroupEquals(B_GROUP)).size(),
                    "Wrong number of jobs in group: " + B_GROUP);
            }),
            dynamicTest("Enhanced Trigger and JobMatcher test", () -> {
                for (int i=0; i < 10; i++) {
                    String group =  i < 5 ? A_GROUP : B_GROUP;
                    JobKey jobKey = JobKey.jobKey("job" + i, group);
                    JobDetail storedJob = store.retrieveJob(jobKey);
                    assertEquals(jobKey, storedJob.getKey());

                    TriggerKey triggerKey = TriggerKey.triggerKey("job" + i, group);
                    Trigger storedTrigger = store.retrieveTrigger(triggerKey);
                    if (i != 4 && i != 9) {
                        assertEquals(triggerKey, storedTrigger.getKey());
                    } else {
                        assertNull(storedTrigger);
                    }
                }
            }),
            dynamicTest("testStoreAndRetrieveTriggersJustTriggerGroupMatchers", () -> {
                //TODO: get by matcher
                List<OperableTrigger> aTriggers = store.getTriggersByTriggerGroup(GroupMatcher.triggerGroupEquals(A_GROUP));
                List<OperableTrigger> bTriggers = store.getTriggersByTriggerGroup(GroupMatcher.triggerGroupEquals(B_GROUP));
                assertEquals(4, aTriggers.size(), "Wrong number of jobs in group: " + A_GROUP);
                assertEquals(4, bTriggers.size(), "Wrong number of jobs in group: " + B_GROUP);
            }),
            dynamicTest("Match exact - only Job Group", () -> {
                //TODO: get by matcher
                List<OperableTrigger> aTriggers = store.getTriggersByJobGroup(GroupMatcher.jobGroupEquals(A_GROUP));
                List<OperableTrigger> bTriggers = store.getTriggersByJobGroup(GroupMatcher.jobGroupEquals(B_GROUP));
                assertEquals(4, aTriggers.size(), "Wrong number of jobs in group: " + A_GROUP);
                assertEquals(4, bTriggers.size(), "Wrong number of jobs in group: " + B_GROUP);
            }),
            dynamicTest("Match exact both", () -> {
                List<OperableTrigger> aTriggers = store.getTriggersByJobAndTriggerGroup(GroupMatcher.jobGroupEquals(A_GROUP), GroupMatcher.triggerGroupEquals(A_GROUP));
                List<OperableTrigger> bTriggers = store.getTriggersByJobAndTriggerGroup(GroupMatcher.jobGroupEquals(B_GROUP), GroupMatcher.triggerGroupEquals(B_GROUP));
                assertEquals(4, aTriggers.size(), "Wrong number of jobs in group: " + A_GROUP);
                assertEquals(4, bTriggers.size(), "Wrong number of jobs in group: " + B_GROUP);
            })
        );
    }

    @Test
    void testMatchers() throws Exception {
        SchedulerSignaler schedSignaler = new SampleSignaler();
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();

        JobStore store = createJobStore("testMatchers");
        store.initialize(loadHelper, schedSignaler);

        JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job1", "aaabbbccc").build();
        store.storeJob(job, true);
        SimpleScheduleBuilder schedule = SimpleScheduleBuilder.simpleSchedule();
        Trigger trigger = TriggerBuilder.newTrigger().withIdentity("trig1", "aaabbbccc").withSchedule(schedule).forJob(job).build();
        store.storeTrigger((OperableTrigger) trigger, true);

        job = JobBuilder.newJob(MyJob.class).withIdentity("job1", "xxxyyyzzz").build();
        store.storeJob(job, true);
        schedule = SimpleScheduleBuilder.simpleSchedule();
        trigger = TriggerBuilder.newTrigger().withIdentity("trig1", "xxxyyyzzz").withSchedule(schedule).forJob(job).build();
        store.storeTrigger((OperableTrigger) trigger, true);

        job = JobBuilder.newJob(MyJob.class).withIdentity("job2", "xxxyyyzzz").build();
        store.storeJob(job, true);
        schedule = SimpleScheduleBuilder.simpleSchedule();
        trigger = TriggerBuilder.newTrigger().withIdentity("trig2", "xxxyyyzzz").withSchedule(schedule).forJob(job).build();
        store.storeTrigger((OperableTrigger) trigger, true);

        Set<JobKey> jkeys = store.getJobKeys(GroupMatcher.anyJobGroup());
        assertEquals(3, jkeys.size(), "Wrong number of jobs found by anything matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupEquals("xxxyyyzzz"));
        assertEquals(2, jkeys.size(), "Wrong number of jobs found by equals matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupEquals("aaabbbccc"));
        assertEquals(1, jkeys.size(), "Wrong number of jobs found by equals matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupStartsWith("aa"));
        assertEquals(1, jkeys.size(), "Wrong number of jobs found by starts with matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupStartsWith("xx"));
        assertEquals(2, jkeys.size(), "Wrong number of jobs found by starts with matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupEndsWith("cc"));
        assertEquals(1, jkeys.size(), "Wrong number of jobs found by ends with matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupEndsWith("zzz"));
        assertEquals(2, jkeys.size(), "Wrong number of jobs found by ends with matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupContains("bc"));
        assertEquals(1, jkeys.size(), "Wrong number of jobs found by contains with matcher");

        jkeys = store.getJobKeys(GroupMatcher.jobGroupContains("yz"));
        assertEquals(2, jkeys.size(), "Wrong number of jobs found by contains with matcher");

        Set<TriggerKey> tkeys = store.getTriggerKeys(GroupMatcher.anyTriggerGroup());
        assertEquals(3, tkeys.size(), "Wrong number of triggers found by anything matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupEquals("xxxyyyzzz"));
        assertEquals(2, tkeys.size(), "Wrong number of triggers found by equals matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupEquals("aaabbbccc"));
        assertEquals(1, tkeys.size(), "Wrong number of triggers found by equals matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupStartsWith("aa"));
        assertEquals(1, tkeys.size(), "Wrong number of triggers found by starts with matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupStartsWith("xx"));
        assertEquals(2, tkeys.size(), "Wrong number of triggers found by starts with matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupEndsWith("cc"));
        assertEquals(1, tkeys.size(), "Wrong number of triggers found by ends with matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupEndsWith("zzz"));
        assertEquals(2, tkeys.size(), "Wrong number of triggers found by ends with matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupContains("bc"));
        assertEquals(1, tkeys.size(), "Wrong number of triggers found by contains with matcher");

        tkeys = store.getTriggerKeys(GroupMatcher.triggerGroupContains("yz"));
        assertEquals(2, tkeys.size(), "Wrong number of triggers found by contains with matcher");
    }

    @Test
    void testMatchersTreatSqlWildcardsLiterally() throws Exception {
        for (String group : new String[] {"a_c", "abc", "a%c", "a[b]c"}) {
            JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job", group).storeDurably().build();
            this.fJobStore.storeJob(job, false);
            OperableTrigger trigger = (OperableTrigger) TriggerBuilder.newTrigger().withIdentity("trig", group)
                .startAt(new Date(System.currentTimeMillis() + 100000)).forJob(job).build();
            trigger.computeFirstFireTime(null);
            this.fJobStore.storeTrigger(trigger, false);
        }

        assertEquals(1, this.fJobStore.getJobDetails(GroupMatcher.jobGroupEquals("a_c")).size());
        assertEquals(Set.of(JobKey.jobKey("job", "a_c")), this.fJobStore.getJobKeys(GroupMatcher.jobGroupStartsWith("a_")));
        assertEquals(Set.of(JobKey.jobKey("job", "a[b]c")), this.fJobStore.getJobKeys(GroupMatcher.jobGroupStartsWith("a[b]")));
        assertEquals(Set.of(TriggerKey.triggerKey("trig", "a%c")), this.fJobStore.getTriggerKeys(GroupMatcher.triggerGroupContains("%")));
        assertEquals(1, this.fJobStore.getTriggersByTriggerGroup(GroupMatcher.triggerGroupEndsWith("_c")).size());

        this.fJobStore.pauseTriggers(GroupMatcher.triggerGroupEquals("a_c"));
        assertEquals(TriggerState.PAUSED, this.fJobStore.getTriggerState(TriggerKey.triggerKey("trig", "a_c")));
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(TriggerKey.triggerKey("trig", "abc")));
        assertEquals(Set.of("a_c"), this.fJobStore.getPausedTriggerGroups());

        this.fJobStore.pauseTriggers(GroupMatcher.triggerGroupEquals("abc"));
        this.fJobStore.resumeTriggers(GroupMatcher.triggerGroupEquals("a_c"));
        assertEquals(Set.of("abc"), this.fJobStore.getPausedTriggerGroups());
    }

    @Test
	void testAcquireTriggers() throws Exception {
		SchedulerSignaler schedSignaler = new SampleSignaler();
		ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
		loadHelper.initialize();
		
        JobStore store = createJobStore("testAcquireTriggers");
		store.initialize(loadHelper, schedSignaler);
		
		// Setup: Store jobs and triggers.
		long MIN = 60 * 1000L;
		Date startTime0 = new Date(System.currentTimeMillis() + MIN); // a min from now.
		for (int i=0; i < 10; i++) {
			Date startTime = new Date(startTime0.getTime() + i * MIN); // a min apart
			JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i).build();
			SimpleScheduleBuilder schedule = SimpleScheduleBuilder.repeatMinutelyForever(2);
			OperableTrigger trigger = (OperableTrigger)TriggerBuilder.newTrigger().withIdentity("job" + i).withSchedule(schedule).forJob(job).startAt(startTime).build();
			
			// Manually trigger the first fire time computation that scheduler would do. Otherwise 
			// the store.acquireNextTriggers() will not work properly.
	        Date fireTime = trigger.computeFirstFireTime(null);
            assertNotNull(fireTime);
			
			store.storeJobAndTrigger(job, trigger);
		}
		
		// Test acquire one trigger at a time
		for (int i=0; i < 10; i++) {
			long noLaterThan = (startTime0.getTime() + i * MIN);
			int maxCount = 1;
			long timeWindow = 0;
			List<OperableTrigger> triggers = store.acquireNextTriggers(noLaterThan, maxCount, timeWindow);
			assertEquals(1, triggers.size());
			assertEquals("job" + i, triggers.get(0).getKey().getName());
			
			// Let's remove the trigger now.
			store.removeJob(triggers.get(0).getJobKey());
		}
	}
	@Test
	void testAcquireTriggersInBatch() throws Exception {
		SchedulerSignaler schedSignaler = new SampleSignaler();
		ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
		loadHelper.initialize();
		
        JobStore store = createJobStore("testAcquireTriggersInBatch");
		store.initialize(loadHelper, schedSignaler);
		
		// Setup: Store jobs and triggers.
		long MIN = 60 * 1000L;
		Date startTime0 = new Date(System.currentTimeMillis() + MIN); // a min from now.
		for (int i=0; i < 10; i++) {
			Date startTime = new Date(startTime0.getTime() + i * MIN); // a min apart
			JobDetail job = JobBuilder.newJob(MyJob.class).withIdentity("job" + i).build();
			SimpleScheduleBuilder schedule = SimpleScheduleBuilder.repeatMinutelyForever(2);
			OperableTrigger trigger = (OperableTrigger)TriggerBuilder.newTrigger().withIdentity("job" + i).withSchedule(schedule).forJob(job).startAt(startTime).build();
			
			// Manually trigger the first fire time computation that scheduler would do. Otherwise 
			// the store.acquireNextTriggers() will not work properly.
	        Date fireTime = trigger.computeFirstFireTime(null);
            assertNotNull(fireTime);
			
			store.storeJobAndTrigger(job, trigger);
		}
		
		// Test acquire batch of triggers at a time
		long noLaterThan = startTime0.getTime() + 10 * MIN;
		int maxCount = 7;
		// time window needs to be big to be able to pick up multiple triggers when they are a minute apart
		long timeWindow = 8 * MIN; 
		List<OperableTrigger> triggers = store.acquireNextTriggers(noLaterThan, maxCount, timeWindow);
		assertEquals(7, triggers.size());
		for (int i=0; i < 7; i++) {
			assertEquals("job" + i, triggers.get(i).getKey().getName());
		}
	}

    @Test
    void testResetErrorTrigger() throws Exception {

        Date baseFireTimeDate = DateBuilder.evenMinuteDateAfterNow();
        long baseFireTime = baseFireTimeDate.getTime();

        // create and store a trigger
        OperableTrigger trigger1 =
                new SimpleTriggerImpl("trigger1", "triggerGroup1", this.fJobDetail.getName(),
                        this.fJobDetail.getGroup(), new Date(baseFireTime + 200000),
                        new Date(baseFireTime + 200000), 2, 2000);

        trigger1.computeFirstFireTime(null);
        this.fJobStore.storeTrigger(trigger1, false);

        long firstFireTime = new Date(trigger1.getNextFireTime().getTime()).getTime();


        // pretend to fire it
        List<OperableTrigger> aqTs = this.fJobStore.acquireNextTriggers(
                firstFireTime + 10000, 1, 0L);
        assertEquals(trigger1.getKey(), aqTs.get(0).getKey());

        List<TriggerFiredResult> fTs = this.fJobStore.triggersFired(aqTs);
        TriggerFiredResult ft = fTs.get(0);

        // get the trigger into error state
        this.fJobStore.triggeredJobComplete(ft.getTriggerFiredBundle().getTrigger(), ft.getTriggerFiredBundle().getJobDetail(), Trigger.CompletedExecutionInstruction.SET_TRIGGER_ERROR);
        TriggerState state = this.fJobStore.getTriggerState(trigger1.getKey());
        assertEquals(TriggerState.ERROR, state);

        // test reset
        this.fJobStore.resetTriggerFromErrorState(trigger1.getKey());
        state = this.fJobStore.getTriggerState(trigger1.getKey());
        assertEquals(TriggerState.NORMAL, state);
    }


    /**
     * Replacing an existing trigger with one of a different concrete type must
     * rewrite extended trigger rows (e.g. SIMPLE -> CRON). Otherwise the base
     * QRTZ_TRIGGERS.TRIGGER_TYPE is updated while the old extension row remains
     * and the new type's extension table is empty, corrupting subsequent reads.
     *
     * @see <a href="https://github.com/quartz-scheduler/quartz/issues/920">#920</a>
     */
    @Test
    void testStoreTriggerReplaceChangesTriggerType() throws Exception {
        Date start = new Date();
        OperableTrigger simple = new SimpleTriggerImpl(
                "typeChangeTrigger", "typeChangeGroup",
                this.fJobDetail.getName(), this.fJobDetail.getGroup(),
                start, null, SimpleTrigger.REPEAT_INDEFINITELY, 400_000L);
        this.fJobStore.storeTrigger(simple, false);

        OperableTrigger loadedSimple = this.fJobStore.retrieveTrigger(simple.getKey());
        assertNotNull(loadedSimple);
        assertTrue(loadedSimple instanceof SimpleTrigger);

        OperableTrigger cron = (OperableTrigger) TriggerBuilder.newTrigger()
                .withIdentity(simple.getKey())
                .forJob(this.fJobDetail)
                .withSchedule(CronScheduleBuilder.cronSchedule("0 0 12 * * ?"))
                .startAt(start)
                .build();

        assertDoesNotThrow(() -> this.fJobStore.storeTrigger(cron, true));

        OperableTrigger reloaded = this.fJobStore.retrieveTrigger(simple.getKey());
        assertNotNull(reloaded, "trigger must remain readable after type-changing replace");
        assertTrue(reloaded instanceof CronTrigger, "replaced trigger should be stored as CronTrigger");
        assertEquals("0 0 12 * * ?", ((CronTrigger) reloaded).getCronExpression());

        // Reverse direction: CRON -> SIMPLE
        OperableTrigger simpleAgain = new SimpleTriggerImpl(
                simple.getKey().getName(), simple.getKey().getGroup(),
                this.fJobDetail.getName(), this.fJobDetail.getGroup(),
                start, null, 3, 60_000L);
        assertDoesNotThrow(() -> this.fJobStore.storeTrigger(simpleAgain, true));

        OperableTrigger reloadedSimple = this.fJobStore.retrieveTrigger(simple.getKey());
        assertNotNull(reloadedSimple);
        assertTrue(reloadedSimple instanceof SimpleTrigger);
        assertEquals(3, ((SimpleTrigger) reloadedSimple).getRepeatCount());
        assertEquals(60_000L, ((SimpleTrigger) reloadedSimple).getRepeatInterval());
    }

    /**
     * Updating a calendar so that it excludes all remaining fire times of a
     * finite trigger must mark the trigger complete rather than persist it as
     * waiting with a null/-1 next fire time, which would make it look misfired.
     *
     * @see <a href="https://github.com/quartz-scheduler/quartz/issues/488">#488</a>
     */
    @Test
    void testCalendarUpdateExcludingAllFireTimesCompletesTriggerAndCanReviveIt() throws Exception {
        java.util.TimeZone utc = java.util.TimeZone.getTimeZone("UTC");
        int year = java.util.Calendar.getInstance(utc).get(java.util.Calendar.YEAR) + 2;

        java.util.Calendar startCal = java.util.Calendar.getInstance(utc);
        startCal.clear();
        startCal.set(year, java.util.Calendar.JANUARY, 15, 0, 0, 0);
        java.util.Calendar fireCal = java.util.Calendar.getInstance(utc);
        fireCal.clear();
        fireCal.set(year, java.util.Calendar.JANUARY, 15, 12, 0, 0);
        java.util.Calendar endCal = java.util.Calendar.getInstance(utc);
        endCal.clear();
        endCal.set(year, java.util.Calendar.JANUARY, 15, 12, 30, 0);
        Date fireTime = fireCal.getTime();

        String calendarName = "calendarUpdateNoFireTimes";
        this.fJobStore.storeCalendar(calendarName, new AnnualCalendar(utc), false, false);

        CronTriggerImpl trigger = new CronTriggerImpl();
        trigger.setName("calendarCronTrigger");
        trigger.setGroup("calendarGroup");
        trigger.setJobName(this.fJobDetail.getName());
        trigger.setJobGroup(this.fJobDetail.getGroup());
        trigger.setCronExpression("0 0 12 * * ?");
        trigger.setTimeZone(utc);
        trigger.setStartTime(startCal.getTime());
        trigger.setEndTime(endCal.getTime());
        trigger.setCalendarName(calendarName);
        trigger.setMisfireInstruction(CronTrigger.MISFIRE_INSTRUCTION_FIRE_ONCE_NOW);
        assertEquals(fireTime, trigger.computeFirstFireTime(new AnnualCalendar(utc)));
        this.fJobStore.storeTrigger(trigger, false);
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(trigger.getKey()));

        AnnualCalendar excludedCalendar = new AnnualCalendar(utc);
        java.util.Calendar excludedDay = java.util.Calendar.getInstance(utc);
        excludedDay.clear();
        excludedDay.set(year, java.util.Calendar.JANUARY, 15, 0, 0, 0);
        excludedCalendar.setDayExcluded(excludedDay, true);
        this.fJobStore.storeCalendar(calendarName, excludedCalendar, true, true);

        OperableTrigger updated = this.fJobStore.retrieveTrigger(trigger.getKey());
        assertNotNull(updated);
        assertNull(updated.getNextFireTime());
        assertEquals(TriggerState.COMPLETE, this.fJobStore.getTriggerState(trigger.getKey()));

        applyMisfires(this.fJobStore, fireTime.getTime());
        assertTrue(this.fJobStore.acquireNextTriggers(fireTime.getTime(), 1, 0L).isEmpty());
        updated = this.fJobStore.retrieveTrigger(trigger.getKey());
        assertNotNull(updated);
        assertNull(updated.getNextFireTime());
        assertEquals(TriggerState.COMPLETE, this.fJobStore.getTriggerState(trigger.getKey()));

        this.fJobStore.storeCalendar(calendarName, new AnnualCalendar(utc), true, true);
        OperableTrigger revived = this.fJobStore.retrieveTrigger(trigger.getKey());
        assertNotNull(revived);
        assertEquals(fireTime, revived.getNextFireTime());
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(trigger.getKey()));
    }

    /**
     * A waiting trigger with no next fire time is persisted as -1 in JDBC.
     * That sentinel must not be treated as a misfired timestamp.
     *
     * @see <a href="https://github.com/quartz-scheduler/quartz/issues/488">#488</a>
     */
    @Test
    void testWaitingTriggerWithoutNextFireTimeIsNotMisfired() throws Exception {
        SimpleTriggerImpl trigger = new SimpleTriggerImpl(
                "noNextFireTime", "calendarGroup",
                this.fJobDetail.getName(), this.fJobDetail.getGroup(),
                new Date(System.currentTimeMillis() + 100_000L), null, 0, 0L);
        trigger.setMisfireInstruction(SimpleTrigger.MISFIRE_INSTRUCTION_FIRE_NOW);
        trigger.setNextFireTime(null);
        this.fJobStore.storeTrigger(trigger, false);

        applyMisfires(this.fJobStore, System.currentTimeMillis() + 200_000L);
        assertTrue(this.fJobStore.acquireNextTriggers(System.currentTimeMillis() + 200_000L, 1, 0L).isEmpty());

        OperableTrigger stored = this.fJobStore.retrieveTrigger(trigger.getKey());
        assertNotNull(stored);
        assertNull(stored.getNextFireTime());
        assertEquals(TriggerState.NORMAL, this.fJobStore.getTriggerState(trigger.getKey()));
    }

    @Test
    void testStoreJobReplacesJob() throws Exception {

        JobDetailImpl testJob = new JobDetailImpl("testDupeJob", "testDupeGroup", MyJob.class);
        testJob.setDescription("123abc");
        testJob.setDurability(true);

        assertDoesNotThrow(() -> {
            fJobStore.storeJob(testJob, false);
        });

        JobDetail origJob = fJobStore.retrieveJob(testJob.getKey());
        assertNotNull(origJob);
        assertEquals(testJob.getKey(), origJob.getKey());
        assertEquals(testJob.getDescription(), origJob.getDescription());

        JobDetailImpl dupeJob = new JobDetailImpl("testDupeJob", "testDupeGroup", MyJob.class);
        dupeJob.setDescription("123abc");
        dupeJob.setDurability(true);

        assertThrows(SchedulerException.class, () -> {
            fJobStore.storeJob(dupeJob, false);
        }, "storing a duplicate job should not succeed with replaceExisting=false");

        assertDoesNotThrow(() -> {
            fJobStore.storeJob(dupeJob, true);
        }, "storing a duplicate job should succeed with replaceExisting=true");

        JobDetail reloadedJob = fJobStore.retrieveJob(testJob.getKey());
        assertNotNull(reloadedJob);
        assertEquals(testJob.getKey(), reloadedJob.getKey());
        assertEquals(testJob.getDescription(), reloadedJob.getDescription());
    }

    @Test
    void testReleasingBlockedTriggerDoesNotAllowConcurrentExecution() throws Exception {
        JobStore store = createJobStore("testReleasingBlockedTrigger");
        ClassLoadHelper loadHelper = new CascadingClassLoadHelper();
        loadHelper.initialize();
        store.initialize(loadHelper, new SampleSignaler());
        store.schedulerStarted();

        JobDetailImpl job = new JobDetailImpl("nonConcurrentJob", "jobGroup", NonConcurrentJob.class);
        job.setDurability(true);
        store.storeJob(job, false);

        Date fireTime = new Date(System.currentTimeMillis() + 1000);
        OperableTrigger t1 = new SimpleTriggerImpl("t1", "group", fireTime);
        t1.setJobKey(job.getKey());
        t1.computeFirstFireTime(null);
        OperableTrigger t2 = new SimpleTriggerImpl("t2", "group", fireTime);
        t2.setJobKey(job.getKey());
        t2.computeFirstFireTime(null);
        store.storeTrigger(t1, false);
        store.storeTrigger(t2, false);

        long noLaterThan = fireTime.getTime() + 10000;
        // Two separate acquisitions, as two cluster nodes would do.
        List<OperableTrigger> first = store.acquireNextTriggers(noLaterThan, 1, 0L);
        List<OperableTrigger> second = store.acquireNextTriggers(noLaterThan, 1, 0L);
        assertEquals(1, first.size());
        assertEquals(1, second.size());
        OperableTrigger running = first.get(0);
        OperableTrigger other = second.get(0);

        // The first trigger fires: the job is now executing and the other trigger gets blocked.
        List<TriggerFiredResult> fired = store.triggersFired(Collections.singletonList(running));
        TriggerFiredBundle bundle = fired.get(0).getTriggerFiredBundle();
        assertNotNull(bundle);
        assertEquals(TriggerState.BLOCKED, store.getTriggerState(other.getKey()));

        // The other trigger cannot fire and is released by its scheduler thread.
        assertNull(store.triggersFired(Collections.singletonList(other)).get(0).getTriggerFiredBundle());
        store.releaseAcquiredTrigger(other);

        // It must remain blocked while the job is still executing.
        assertEquals(TriggerState.BLOCKED, store.getTriggerState(other.getKey()));
        assertTrue(store.acquireNextTriggers(noLaterThan, 1, 0L).isEmpty());

        // Once the job completes the other trigger becomes available again.
        store.triggeredJobComplete(running, bundle.getJobDetail(), Trigger.CompletedExecutionInstruction.NOOP);
        assertEquals(TriggerState.NORMAL, store.getTriggerState(other.getKey()));
        List<OperableTrigger> afterCompletion = store.acquireNextTriggers(noLaterThan, 1, 0L);
        assertEquals(1, afterCompletion.size());
        assertEquals(other.getKey(), afterCompletion.get(0).getKey());

        destroyJobStore("testReleasingBlockedTrigger");
    }

    @DisallowConcurrentExecution
    public static class NonConcurrentJob implements Job {
        public void execute(JobExecutionContext context) {
        }
    }

    public static class SampleSignaler implements SchedulerSignaler {
        volatile int fMisfireCount = 0;
        private volatile Date currentTime;

        public void setCurrentTime(Date currentTime) {
            this.currentTime = currentTime;
        }

        @Override
        public Date getCurrentTime() {
            Date configuredTime = currentTime;
            return configuredTime == null ? new Date() : new Date(configuredTime.getTime());
        }

        @Override
        public void notifyTriggerListenersMisfired(Trigger trigger) {
        	System.out.println("Trigger misfired: " + trigger.getKey() + ", fire time: " + trigger.getNextFireTime());
            fMisfireCount++;
        }

        public void signalSchedulingChange(long candidateNewNextFireTime) {
        }

        public void notifySchedulerListenersFinalized(Trigger trigger) {
        }

        public void notifySchedulerListenersJobDeleted(JobKey jobKey) {
        }
        
        public void notifySchedulerListenersError(String string, SchedulerException jpe) {
        }
    }

    /** An empty job for testing purpose. */
    public static class MyJob implements Job {
        public void execute(JobExecutionContext context) throws JobExecutionException {
            //
        }
    }

}

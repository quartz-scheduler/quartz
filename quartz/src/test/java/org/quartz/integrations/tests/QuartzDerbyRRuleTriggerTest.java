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
 *
 */
package org.quartz.integrations.tests;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.number.OrderingComparison.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.RRuleScheduleBuilder;
import org.quartz.RRuleTrigger;
import org.quartz.TriggerBuilder;

import static org.quartz.integrations.tests.TrackingJob.SCHEDULED_TIMES_KEY;
import static org.quartz.integrations.tests.TrackingJob.awaitScheduledTimes;

/**
 * An integration test for the Quartz JDBC (DERBY) scheduler with an
 * {@link RRuleTrigger}. This exercises the RRULE persistence delegate and the
 * {@code QRTZ_RRULE_TRIGGERS} DDL end to end.
 */
public class QuartzDerbyRRuleTriggerTest extends QuartzDerbyTestSupport {
    @Test
    void testClearRemovesRRuleTriggerAndExtension() throws Exception {
        RRuleTrigger trigger = TriggerBuilder.newTrigger()
                .withIdentity("clearRrule")
                .withSchedule(RRuleScheduleBuilder.rruleSchedule("FREQ=DAILY"))
                .startAt(new java.util.Date(System.currentTimeMillis() + 86_400_000L))
                .build();
        JobDetail jobDetail = JobBuilder.newJob(TrackingJob.class).withIdentity("clearRruleJob").build();
        scheduler.scheduleJob(jobDetail, trigger);

        scheduler.clear();

        assertNull(scheduler.getTrigger(trigger.getKey()));
    }

    @Test
    void testRRuleRepeatCount() throws Exception {
        RRuleTrigger trigger = TriggerBuilder.newTrigger()
                .withIdentity("test")
                .withSchedule(RRuleScheduleBuilder.rruleSchedule("FREQ=SECONDLY"))
                .build();
        List<Long> scheduledTimes = Collections.synchronizedList(new LinkedList<Long>());
        scheduler.getContext().put(SCHEDULED_TIMES_KEY, scheduledTimes);
        JobDetail jobDetail = JobBuilder.newJob(TrackingJob.class).withIdentity("test").build();
        scheduler.scheduleJob(jobDetail, trigger);

        List<Long> times = awaitScheduledTimes(scheduledTimes, 3);
        assertThat(times, hasSize(greaterThanOrEqualTo(3)));

        long baseline = times.get(0);
        assertThat(baseline % 1000, is(0L));
        for (int i = 1; i < times.size(); i++) {
            assertThat(times.get(i), is(baseline + TimeUnit.SECONDS.toMillis(i)));
        }
    }
}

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
package org.quartz.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.quartz.CronScheduleBuilder.dailyAtHourAndMinute;
import static org.quartz.JobBuilder.newJob;
import static org.quartz.TriggerBuilder.newTrigger;

import java.io.IOException;
import java.io.InvalidClassException;
import java.math.BigDecimal;
import java.net.ServerSocket;
import java.util.Collections;
import java.util.Properties;
import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

/**
 * Tests the optional filter for the arguments of calls that reach an exported
 * scheduler over RMI.
 */
class RemoteSchedulerObjectInputFilterTest {

    private static final String FILTER = "java.lang.*;java.util.*;sun.util.calendar.*;org.quartz.**;!*";

    private static final JobKey JOB_KEY = new JobKey("job");

    private Scheduler scheduler;

    private RemoteScheduler client;

    @AfterEach
    void tearDown() throws SchedulerException {
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }

    @Test
    void testAllowedArgumentsAreAccepted() throws Exception {
        exportScheduler(FILTER);

        client.scheduleJob(jobWith("text"), newTrigger()
                .withSchedule(dailyAtHourAndMinute(1, 0).inTimeZone(TimeZone.getTimeZone("America/New_York"))).build());

        assertEquals("text", scheduler.getJobDetail(JOB_KEY).getJobDataMap().get("value"));
    }

    @Test
    void testOtherClassesAreRejected() throws Exception {
        exportScheduler(FILTER);

        Throwable cause = assertThrows(SchedulerException.class, () -> client.addJob(jobWith(BigDecimal.ONE), false));
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }

        assertEquals(InvalidClassException.class, cause.getClass());
        assertFalse(scheduler.checkExists(JOB_KEY));
    }

    @Test
    void testArgumentsAreNotFilteredByDefault() throws Exception {
        exportScheduler(null);

        client.addJob(jobWith(BigDecimal.ONE), false);

        assertEquals(BigDecimal.ONE, scheduler.getJobDetail(JOB_KEY).getJobDataMap().get("value"));
    }

    private void exportScheduler(String filter) throws Exception {
        int registryPort = freePort();
        String name = getClass().getSimpleName();

        Properties props = new Properties();
        props.setProperty(StdSchedulerFactory.PROP_SCHED_INSTANCE_NAME, name);
        props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_EXPORT, "true");
        props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_PORT, String.valueOf(registryPort));
        props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_SERVER_PORT, String.valueOf(freePort()));
        props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_CREATE_REGISTRY, "always");
        props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_BIND_NAME, name);
        props.setProperty("org.quartz.threadPool.threadCount", "1");
        if (filter != null) {
            props.setProperty(StdSchedulerFactory.PROP_SCHED_RMI_OBJECT_INPUT_FILTER, filter);
        }

        scheduler = new StdSchedulerFactory(props).getScheduler();
        client = new RemoteScheduler(name, "localhost", registryPort);
    }

    private static JobDetail jobWith(Object value) {
        return newJob(TestJob.class).withIdentity(JOB_KEY).storeDurably()
                .usingJobData(new JobDataMap(Collections.singletonMap("value", value))).build();
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    public static class TestJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
        }
    }
}

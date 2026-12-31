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
package org.quartz.integrations.tests;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

/**
 *
 * @author cdennis
 */
public class TrackingJob implements Job {
    public static String SCHEDULED_TIMES_KEY = "TrackingJob.ScheduledTimes";

    /**
     * Wait for at least {@code minimumCount} tracked fires, then return a sorted
     * snapshot of the scheduled fire times. Job executions can complete out of
     * order on the scheduler thread pool, so callers must not rely on the order
     * in which jobs append their scheduled fire times.
     */
    public static List<Long> awaitScheduledTimes(List<Long> scheduledTimes, int minimumCount)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (scheduledTimes.size() < minimumCount && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }

        List<Long> snapshot;
        synchronized (scheduledTimes) {
            snapshot = new ArrayList<>(scheduledTimes);
        }
        Collections.sort(snapshot);
        return snapshot;
    }

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        try {
            Scheduler scheduler = context.getScheduler();
            List<Long> scheduledFires = (List<Long>)scheduler.getContext().get(SCHEDULED_TIMES_KEY);
            scheduledFires.add(context.getScheduledFireTime().getTime());
        } catch (SchedulerException e) {
            throw new JobExecutionException(e);
        }
    }
}

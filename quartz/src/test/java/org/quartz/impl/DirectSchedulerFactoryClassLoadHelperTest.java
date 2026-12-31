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
package org.quartz.impl;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.simpl.RAMJobStore;
import org.quartz.simpl.SimpleThreadPool;
import org.quartz.spi.ClassLoadHelper;
import org.quartz.spi.SchedulerPlugin;
import org.quartz.spi.SchedulerSignaler;

class DirectSchedulerFactoryClassLoadHelperTest {

    @Test
    void customClassLoadHelperIsUsedForJobStoreAndPlugins() throws SchedulerException {
        DirectSchedulerFactory factory = DirectSchedulerFactory.getInstance();
        ClassLoadHelper classLoadHelper = mock(ClassLoadHelper.class);
        String schedulerName = "DirectSchedulerFactoryClassLoadHelperTest";
        AtomicReference<ClassLoadHelper> jobStoreHelper = new AtomicReference<>();
        AtomicReference<ClassLoadHelper> pluginHelper = new AtomicReference<>();

        RAMJobStore jobStore = new RAMJobStore() {
            @Override
            public void initialize(ClassLoadHelper loadHelper, SchedulerSignaler signaler) {
                jobStoreHelper.set(loadHelper);
                super.initialize(loadHelper, signaler);
            }
        };

        SchedulerPlugin plugin = new SchedulerPlugin() {
            @Override
            public void initialize(String name, Scheduler scheduler, ClassLoadHelper loadHelper) {
                pluginHelper.set(loadHelper);
            }

            @Override
            public void start() {
            }

            @Override
            public void shutdown() {
            }
        };

        Scheduler scheduler = null;
        try {
            factory.setClassLoadHelper(classLoadHelper);
            assertSame(classLoadHelper, factory.getClassLoadHelper());

            factory.createScheduler(
                    schedulerName,
                    "Instance1",
                    new SimpleThreadPool(1, Thread.NORM_PRIORITY),
                    jobStore,
                    Collections.singletonMap("TestPlugin", plugin),
                    null,
                    -1,
                    0,
                    0,
                    false,
                    null);

            scheduler = factory.getScheduler(schedulerName);
            assertSame(classLoadHelper, jobStoreHelper.get());
            assertSame(classLoadHelper, pluginHelper.get());
            verify(classLoadHelper, times(1)).initialize();
        } finally {
            factory.setClassLoadHelper(null);
            if (scheduler != null) {
                scheduler.shutdown();
            }
        }
    }
}

/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package org.quartz.integrations.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.quartz.JobBuilder.newJob;
import static org.quartz.TriggerBuilder.newTrigger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.quartz.DateBuilder.IntervalUnit;
import org.quartz.JobDetail;
import org.quartz.TriggerKey;
import org.quartz.impl.jdbcjobstore.TriggerPersistenceDelegate;
import org.quartz.impl.matchers.GroupMatcher;
import org.quartz.spi.OperableTrigger;
import org.quartz.utils.DBConnectionManager;

/**
 * Verifies that scheduler.clear() clears extension tables registered through
 * custom {@link TriggerPersistenceDelegate} implementations.
 *
 * @see <a href="https://github.com/quartz-scheduler/quartz/issues/636">#636</a>
 */
public class QuartzDerbyCustomTriggerClearTest extends QuartzDerbyTestSupport {

    private static final String CUSTOM_TABLE = "QRTZ_CUSTOM_TRIGGERS";

    @Override
    protected Properties createSchedulerProperties() {
        Properties properties = super.createSchedulerProperties();
        properties.put(
                "org.quartz.jobStore.driverDelegateInitString",
                "triggerPersistenceDelegateClasses=" + CustomTriggerPersistenceDelegate.class.getName());
        return properties;
    }

    @Test
    void testClearRemovesCustomTriggerExtensionsBeforeBaseTriggers() throws Exception {
        Connection conn = DBConnectionManager.getInstance().getConnection("myDS");
        try {
            Statement statement = conn.createStatement();
            statement.executeUpdate(
                    "create table " + CUSTOM_TABLE + " ("
                            + "sched_name varchar(120) not null,"
                            + "trigger_name varchar(200) not null,"
                            + "trigger_group varchar(200) not null,"
                            + "primary key (sched_name, trigger_name, trigger_group),"
                            + "foreign key (sched_name, trigger_name, trigger_group) "
                            + "references qrtz_triggers(sched_name, trigger_name, trigger_group))");
            statement.close();
        } finally {
            conn.close();
        }

        try {
            TriggerKey triggerKey = new TriggerKey("customTrigger", "customGroup");
            QuartzDatabaseSimplePropertiesTest.TestTriggerImpl trigger =
                    (QuartzDatabaseSimplePropertiesTest.TestTriggerImpl) newTrigger()
                            .withIdentity(triggerKey)
                            .withSchedule(new QuartzDatabaseSimplePropertiesTest.TestTriggerScheduleBuilder())
                            .startAt(org.quartz.DateBuilder.futureDate(1, IntervalUnit.DAY))
                            .build();
            JobDetail job = newJob(HelloJob.class).withIdentity("customJob").build();

            scheduler.scheduleJob(job, trigger);
            assertEquals(1, countCustomRows());

            scheduler.clear();

            assertNull(scheduler.getTrigger(triggerKey));
            assertEquals(0, countCustomRows());
            assertEquals(0, scheduler.getJobKeys(GroupMatcher.anyJobGroup()).size());
        } finally {
            Connection cleanupConn = DBConnectionManager.getInstance().getConnection("myDS");
            try {
                Statement statement = cleanupConn.createStatement();
                statement.executeUpdate("drop table " + CUSTOM_TABLE);
                statement.close();
            } catch (SQLException ignored) {
                // The table may already be gone if schema cleanup ran first.
            } finally {
                cleanupConn.close();
            }
        }
    }

    private int countCustomRows() throws SQLException {
        Connection conn = DBConnectionManager.getInstance().getConnection("myDS");
        try {
            PreparedStatement ps = conn.prepareStatement("select count(*) from " + CUSTOM_TABLE);
            ResultSet rs = ps.executeQuery();
            rs.next();
            int count = rs.getInt(1);
            rs.close();
            ps.close();
            return count;
        } finally {
            conn.close();
        }
    }

    public static class CustomTriggerPersistenceDelegate implements TriggerPersistenceDelegate {

        private String tablePrefix;
        private String schedNameLiteral;

        @Override
        public void initialize(String tablePrefix, String schedulerName) {
            this.tablePrefix = tablePrefix;
            this.schedNameLiteral = "'" + schedulerName + "'";
        }

        @Override
        public boolean canHandleTriggerType(OperableTrigger trigger) {
            return trigger instanceof QuartzDatabaseSimplePropertiesTest.TestTriggerImpl;
        }

        @Override
        public String getHandledTriggerTypeDiscriminator() {
            return "CUST";
        }

        @Override
        public int insertExtendedTriggerProperties(Connection conn, OperableTrigger trigger, String state,
                JobDetail jobDetail) throws SQLException {
            PreparedStatement ps = conn.prepareStatement(
                    "insert into " + tablePrefix + "CUSTOM_TRIGGERS "
                            + "(sched_name, trigger_name, trigger_group) values ("
                            + schedNameLiteral + ", ?, ?)");
            try {
                ps.setString(1, trigger.getKey().getName());
                ps.setString(2, trigger.getKey().getGroup());
                return ps.executeUpdate();
            } finally {
                ps.close();
            }
        }

        @Override
        public int updateExtendedTriggerProperties(Connection conn, OperableTrigger trigger, String state,
                JobDetail jobDetail) throws SQLException {
            return 0;
        }

        @Override
        public int deleteExtendedTriggerProperties(Connection conn, TriggerKey triggerKey) throws SQLException {
            PreparedStatement ps = conn.prepareStatement(
                    "delete from " + tablePrefix + "CUSTOM_TRIGGERS where sched_name = "
                            + schedNameLiteral + " and trigger_name = ? and trigger_group = ?");
            try {
                ps.setString(1, triggerKey.getName());
                ps.setString(2, triggerKey.getGroup());
                return ps.executeUpdate();
            } finally {
                ps.close();
            }
        }

        @Override
        public TriggerPropertyBundle loadExtendedTriggerProperties(Connection conn, TriggerKey triggerKey) {
            throw new UnsupportedOperationException();
        }
    }
}

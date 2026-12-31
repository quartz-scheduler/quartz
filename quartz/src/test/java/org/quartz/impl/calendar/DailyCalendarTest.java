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
package org.quartz.impl.calendar;

import java.text.ParseException;
import java.time.Duration;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.quartz.SerializationTestSupport;
import org.quartz.impl.triggers.CronTriggerImpl;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test for DailyCalendar.
 */
public class DailyCalendarTest extends SerializationTestSupport {
    private static final String[] VERSIONS = new String[] {"1.5.2"};

    @Test
    void testStringStartEndTimes() {
        DailyCalendar dailyCalendar = new DailyCalendar("1:20", "14:50");
        assertTrue(dailyCalendar.toString().indexOf("01:20:00:000 - 14:50:00:000") > 0);
        
        dailyCalendar = new DailyCalendar("1:20:1:456", "14:50:15:2");
        assertTrue(dailyCalendar.toString().indexOf("01:20:01:456 - 14:50:15:002") > 0);
    }

    @Test
    void testStringInvertTimeRange() {
        DailyCalendar dailyCalendar = new DailyCalendar("1:20", "14:50");
        dailyCalendar.setInvertTimeRange(true);
        assertTrue(dailyCalendar.toString().indexOf("inverted: true") > 0);

        dailyCalendar.setInvertTimeRange(false);
        assertTrue(dailyCalendar.toString().indexOf("inverted: false") > 0);
    }
    
    @Test
    void testStartAndEndOfDayAreIncluded() {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        DailyCalendar dailyCalendar = new DailyCalendar("8:00", "17:00");
        dailyCalendar.setTimeZone(tz);

        java.util.Calendar cal = java.util.Calendar.getInstance(tz);
        cal.clear();
        cal.set(2024, java.util.Calendar.MARCH, 15, 0, 0, 0);
        long startOfDay = cal.getTimeInMillis();
        long endOfDay = startOfDay + 24L * 60 * 60 * 1000 - 1;

        assertTrue(dailyCalendar.isTimeIncluded(startOfDay), "00:00:00.000 is outside the excluded range");
        assertTrue(dailyCalendar.isTimeIncluded(endOfDay), "23:59:59.999 is outside the excluded range");
        assertEquals(endOfDay, dailyCalendar.getNextIncludedTime(endOfDay - 1));
        assertEquals(startOfDay, dailyCalendar.getNextIncludedTime(startOfDay - 1));
    }

    @Test
    void testRangeTouchingStartAndEndOfDayStaysExcluded() {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        java.util.Calendar cal = java.util.Calendar.getInstance(tz);
        cal.clear();
        cal.set(2024, java.util.Calendar.MARCH, 15, 0, 0, 0);
        long startOfDay = cal.getTimeInMillis();
        long endOfDay = startOfDay + 24L * 60 * 60 * 1000 - 1;

        DailyCalendar morning = new DailyCalendar("0:00", "8:00");
        morning.setTimeZone(tz);
        assertFalse(morning.isTimeIncluded(startOfDay));
        assertTrue(morning.isTimeIncluded(endOfDay));

        DailyCalendar evening = new DailyCalendar("17:00", "23:59:59:999");
        evening.setTimeZone(tz);
        assertTrue(evening.isTimeIncluded(startOfDay));
        assertFalse(evening.isTimeIncluded(endOfDay));
    }

    @Test
    void testMidnightCronTriggerFiresWithDailyCalendar() throws ParseException {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        DailyCalendar dailyCalendar = new DailyCalendar("8:00", "17:00");
        dailyCalendar.setTimeZone(tz);

        java.util.Calendar cal = java.util.Calendar.getInstance(tz);
        cal.clear();
        cal.set(2024, java.util.Calendar.MARCH, 15, 12, 0, 0);

        CronTriggerImpl trigger = new CronTriggerImpl();
        trigger.setName("midnight");
        trigger.setCronExpression("0 0 0 * * ?");
        trigger.setTimeZone(tz);
        trigger.setStartTime(cal.getTime());

        cal.set(2024, java.util.Calendar.MARCH, 16, 0, 0, 0);
        Date firstFireTime = trigger.computeFirstFireTime(dailyCalendar);
        assertEquals(cal.getTime(), firstFireTime);
    }

    // Issue #601
    @Test
    void testChainedInvertedDailyCalendarsWithNoCommonTimeReturnZero() {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        AnnualCalendar annual = new AnnualCalendar();
        annual.setTimeZone(tz);
        Calendar excludedDay = Calendar.getInstance(tz);
        excludedDay.clear();
        excludedDay.set(1990, Calendar.JUNE, 23, 12, 0, 0);
        annual.setDayExcluded((Calendar) excludedDay.clone(), true);

        DailyCalendar first = new DailyCalendar(annual, "06:00", "07:00");
        first.setTimeZone(tz);
        first.setInvertTimeRange(true);

        DailyCalendar second = new DailyCalendar(first, "09:00", "10:00");
        second.setTimeZone(tz);
        second.setInvertTimeRange(true);

        Calendar now = Calendar.getInstance(tz);
        now.clear();
        now.set(2024, Calendar.JUNE, 23, 12, 0, 0);

        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertEquals(0L, second.getNextIncludedTime(now.getTimeInMillis())));
    }

    // Issue #601
    @Test
    void testChainedInvertedDailyCalendarsWithOverlapFindNextIncludedTime() {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        AnnualCalendar annual = new AnnualCalendar();
        annual.setTimeZone(tz);
        Calendar excludedDay = Calendar.getInstance(tz);
        excludedDay.clear();
        excludedDay.set(2024, Calendar.JUNE, 23, 12, 0, 0);
        annual.setDayExcluded((Calendar) excludedDay.clone(), true);

        DailyCalendar first = new DailyCalendar(annual, "06:00", "10:00");
        first.setTimeZone(tz);
        first.setInvertTimeRange(true);

        DailyCalendar second = new DailyCalendar(first, "09:00", "11:00");
        second.setTimeZone(tz);
        second.setInvertTimeRange(true);

        Calendar query = Calendar.getInstance(tz);
        query.clear();
        query.set(2024, Calendar.JUNE, 23, 8, 0, 0);

        Calendar expected = Calendar.getInstance(tz);
        expected.clear();
        expected.set(2024, Calendar.JUNE, 24, 9, 0, 0);

        long next = second.getNextIncludedTime(query.getTimeInMillis());
        assertEquals(expected.getTimeInMillis(), next);
        assertTrue(second.isTimeIncluded(next));
    }

    // Issue #601
    @Test
    void testDailyCalendarReturnsZeroWhenBaseCalendarExcludesEverything() {
        WeeklyCalendar base = new WeeklyCalendar();
        for (int day = Calendar.SUNDAY; day <= Calendar.SATURDAY; day++) {
            base.setDayExcluded(day, true);
        }
        DailyCalendar daily = new DailyCalendar(base, "09:00", "10:00");
        daily.setInvertTimeRange(true);

        Calendar query = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        query.clear();
        query.set(2024, Calendar.MARCH, 15, 12, 0, 0);

        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertEquals(0L, daily.getNextIncludedTime(query.getTimeInMillis())));
    }

    /**
     * Get the object to serialize when generating serialized file for future
     * tests, and against which to validate deserialized object.
     */
    @Override
    protected Object getTargetObject() {
        DailyCalendar c = new DailyCalendar("01:20:01:456", "14:50:15:002");
        c.setDescription("description");
        c.setInvertTimeRange(true);
        
        return c;
    }
    
    /**
     * Get the Quartz versions for which we should verify
     * serialization backwards compatibility.
     */
    @Override
    protected String[] getVersions() {
        return VERSIONS;
    }
    
    /**
     * Verify that the target object and the object we just deserialized 
     * match.
     */
    @Override
    protected void verifyMatch(Object target, Object deserialized) {
        DailyCalendar targetCalendar = (DailyCalendar)target;
        DailyCalendar deserializedCalendar = (DailyCalendar)deserialized;
        
        assertNotNull(deserializedCalendar);
        assertEquals(targetCalendar.getDescription(), deserializedCalendar.getDescription());
        assertTrue(deserializedCalendar.getInvertTimeRange());
        assertNull(deserializedCalendar.getTimeZone());
        assertTrue(deserializedCalendar.toString().indexOf("01:20:01:456 - 14:50:15:002") > 0);
    }
}

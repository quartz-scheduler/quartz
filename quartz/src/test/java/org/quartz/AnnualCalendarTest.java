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

import java.time.Duration;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.quartz.impl.calendar.AnnualCalendar;

import static org.junit.jupiter.api.Assertions.*;


/**
 * Unit test for AnnualCalendar serialization backwards compatibility.
 */
public class AnnualCalendarTest extends SerializationTestSupport {
    private static final String[] VERSIONS = new String[] {"1.5.1"};
    
    private static final TimeZone EST_TIME_ZONE = TimeZone.getTimeZone("America/New_York"); 

    /**
     * Get the object to serialize when generating serialized file for future
     * tests, and against which to validate deserialized object.
     */
    @Override
    protected Object getTargetObject() {
        AnnualCalendar c = new AnnualCalendar();
        
        c.setDescription("description");
        
        Calendar cal = Calendar.getInstance(EST_TIME_ZONE, Locale.US); 
        cal.clear();
        cal.set(2005, Calendar.JANUARY, 20, 10, 5, 15);
        
        c.setDayExcluded(cal, true);
        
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
        AnnualCalendar targetCalendar = (AnnualCalendar)target;
        AnnualCalendar deserializedCalendar = (AnnualCalendar)deserialized;
        
        assertNotNull(deserializedCalendar);
        assertEquals(targetCalendar.getDescription(), deserializedCalendar.getDescription());
        assertEquals(targetCalendar.getDaysExcluded(), deserializedCalendar.getDaysExcluded());
        assertNull(deserializedCalendar.getTimeZone());
    }

    /**
     * Tests if method <code>setDaysExcluded</code> protects the property daysExcluded against nulling.
     * See: QUARTZ-590
     */
    @Test
    void testDaysExcluded() {
		AnnualCalendar annualCalendar = new AnnualCalendar();
		
		annualCalendar.setDaysExcluded(null);
		
		assertNotNull(annualCalendar.getDaysExcluded(),"Annual calendar daysExcluded property should have been set to empty ArrayList, not null.");
    }

    /**
     * Tests the parameter <code>exclude</code> in a method <code>setDaysExcluded</code>
     * of class <code>org.quartz.impl.calendar.AnnualCalendar</code>
     */
    @Test
    void testExclude() {
        AnnualCalendar annualCalendar = new AnnualCalendar();
        Calendar day = Calendar.getInstance();

        day.set(Calendar.MONTH, 9);
        day.set(Calendar.DAY_OF_MONTH, 15);
        annualCalendar.setDayExcluded(day, false);

        assertFalse(annualCalendar.isDayExcluded(day), "The day 15 October is not expected to be excluded but it is");

        day.set(Calendar.MONTH, 9);
        day.set(Calendar.DAY_OF_MONTH, 15);
        annualCalendar.setDayExcluded((Calendar) day.clone(), true);

        day.set(Calendar.MONTH, 10);
        day.set(Calendar.DAY_OF_MONTH, 12);
        annualCalendar.setDayExcluded((Calendar) day.clone(), true);

        day.set(Calendar.MONTH, 8);
        day.set(Calendar.DAY_OF_MONTH, 1);
        annualCalendar.setDayExcluded((Calendar) day.clone(), true);

        assertTrue(annualCalendar.isDayExcluded(day), "The day 15 October is expected to be excluded but it is not");

        day.set(Calendar.MONTH, 9);
        day.set(Calendar.DAY_OF_MONTH, 15);
        annualCalendar.setDayExcluded((Calendar) day.clone(), false);

        assertFalse(annualCalendar.isDayExcluded(day), "The day 15 October is not expected to be excluded but it is");
    }

    /**
     * QUARTZ-679 Test if the annualCalendar works over years
     */
    @Test
    void testDaysExcludedOverTime() {
        AnnualCalendar annualCalendar = new AnnualCalendar();
        Calendar day = Calendar.getInstance();
        
        day.set(Calendar.MONTH, Calendar.JUNE);
        day.set(Calendar.YEAR, 2005);
        day.set(Calendar.DAY_OF_MONTH, 23);
        
        annualCalendar.setDayExcluded((Calendar) day.clone(), true);
        
    	day.set(Calendar.YEAR, 2008);
    	day.set(Calendar.MONTH, Calendar.FEBRUARY);
    	day.set(Calendar.DAY_OF_MONTH, 1);
    	annualCalendar.setDayExcluded((Calendar) day.clone(), true);
 
    	assertTrue(annualCalendar.isDayExcluded(day), "The day 1 February is expected to be excluded but it is not");
    }

    // Issue #549
    @Test
    void testGetNextIncludedTimeReturnsZeroWhenAllDaysExcluded() {
        AnnualCalendar annualCalendar = new AnnualCalendar();
        annualCalendar.setTimeZone(EST_TIME_ZONE);
        Calendar day = Calendar.getInstance(EST_TIME_ZONE, Locale.US);
        day.clear();
        for (int month = Calendar.JANUARY; month <= Calendar.DECEMBER; month++) {
            day.set(2023, month, 1, 12, 0, 0);
            int maxDay = day.getActualMaximum(Calendar.DAY_OF_MONTH);
            for (int dayOfMonth = 1; dayOfMonth <= maxDay; dayOfMonth++) {
                day.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                annualCalendar.setDayExcluded((Calendar) day.clone(), true);
            }
        }

        Calendar query = Calendar.getInstance(EST_TIME_ZONE, Locale.US);
        query.clear();
        query.set(2023, Calendar.JUNE, 15, 13, 0, 0);

        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertEquals(0L, annualCalendar.getNextIncludedTime(query.getTimeInMillis())));
    }

    // Issue #549
    @Test
    void testGetNextIncludedTimeFindsRemainingDayAfterFullYearSearch() {
        AnnualCalendar annualCalendar = new AnnualCalendar();
        annualCalendar.setTimeZone(EST_TIME_ZONE);
        Calendar day = Calendar.getInstance(EST_TIME_ZONE, Locale.US);
        day.clear();
        for (int month = Calendar.JANUARY; month <= Calendar.DECEMBER; month++) {
            day.set(2024, month, 1, 12, 0, 0);
            int maxDay = day.getActualMaximum(Calendar.DAY_OF_MONTH);
            for (int dayOfMonth = 1; dayOfMonth <= maxDay; dayOfMonth++) {
                day.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                if (month != Calendar.DECEMBER || dayOfMonth != 31) {
                    annualCalendar.setDayExcluded((Calendar) day.clone(), true);
                }
            }
        }

        Calendar query = Calendar.getInstance(EST_TIME_ZONE, Locale.US);
        query.clear();
        query.set(2023, Calendar.JANUARY, 1, 13, 0, 0);

        Calendar expected = Calendar.getInstance(EST_TIME_ZONE, Locale.US);
        expected.clear();
        expected.set(2023, Calendar.DECEMBER, 31, 0, 0, 0);

        assertEquals(expected.getTimeInMillis(), annualCalendar.getNextIncludedTime(query.getTimeInMillis()));
    }

    /**
     * Part 2 of the tests of QUARTZ-679
     */
    @Test
    void testRemoveInTheFuture() {
        AnnualCalendar annualCalendar = new AnnualCalendar();
        Calendar day = Calendar.getInstance();
        
        day.set(Calendar.MONTH, Calendar.JUNE);
        day.set(Calendar.YEAR, 2005);
        day.set(Calendar.DAY_OF_MONTH, 23);
        
        annualCalendar.setDayExcluded((Calendar) day.clone(), true);

    	// Trying to remove the 23th of June
        day.set(Calendar.MONTH, Calendar.JUNE);
        day.set(Calendar.YEAR, 2008);
        day.set(Calendar.DAY_OF_MONTH, 23);
        annualCalendar.setDayExcluded((Calendar) day.clone(), false);

        assertFalse(annualCalendar.isDayExcluded(day), "The day 23 June is not expected to be excluded but it is");
    }

}

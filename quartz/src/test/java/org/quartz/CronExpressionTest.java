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

import org.junit.jupiter.api.Test;

import java.io.*;
import java.text.ParseException;
import java.time.Instant;
import java.util.*;
import java.util.Calendar;

import static org.junit.jupiter.api.Assertions.*;

public class CronExpressionTest extends SerializationTestSupport {
    private static final String[] VERSIONS = new String[] {"1.5.2"};

    private static final TimeZone EST_TIME_ZONE = TimeZone.getTimeZone("US/Eastern"); 

    /**
     * Get the object to serialize when generating serialized file for future
     * tests, and against which to validate deserialized object.
     */
    @Override
    protected Object getTargetObject() throws ParseException {
        CronExpression cronExpression = new CronExpression("0 15 10 * * ? 2005");
        cronExpression.setTimeZone(EST_TIME_ZONE);
        
        return cronExpression;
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
        CronExpression targetCronExpression = (CronExpression)target;
        CronExpression deserializedCronExpression = (CronExpression)deserialized;
        
        assertNotNull(deserializedCronExpression);
        assertEquals(targetCronExpression.getCronExpression(), deserializedCronExpression.getCronExpression());
        assertEquals(targetCronExpression.getTimeZone(), deserializedCronExpression.getTimeZone());
    }

    void testTooManyTokens() throws Exception {
        try {
            new CronExpression("0 15 10 * * ? 2005 *"); // too many tokens/terms in expression
            fail("Expected ParseException did not occur for invalid expression");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().contains("too many"),
                    "Incorrect ParseException thrown");
        }

    }

    /*
     * Test method for 'org.quartz.CronExpression.isSatisfiedBy(Date)'.
     */
    @Test
    void testIsSatisfiedBy() throws Exception {
        CronExpression cronExpression = new CronExpression("0 15 10 * * ? 2005");
        
        Calendar cal = Calendar.getInstance();
        
        cal.set(2005, Calendar.JUNE, 1, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(Calendar.DAY_OF_MONTH, 30);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(Calendar.YEAR, 2006);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.JUNE, 1, 10, 16, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.JUNE, 1, 10, 14, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test for March
        cal = Calendar.getInstance();
        cal.set(2005, Calendar.MARCH, 1, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(Calendar.DAY_OF_MONTH, 31);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.MARCH, 1, 10, 16, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.MARCH, 1, 10, 14, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test for February
        cal = Calendar.getInstance();
        cal.set(2005, Calendar.FEBRUARY, 1, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(Calendar.DAY_OF_MONTH, 28);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.FEBRUARY, 1, 10, 16, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal = Calendar.getInstance();
        cal.set(2005, Calendar.FEBRUARY, 1, 10, 14, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test specific day of month
        cronExpression = new CronExpression("0 15 10 12 * ? 2005");
        cal.set(2005, Calendar.DECEMBER, 12, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 11, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 13, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
    }

    @Test
    void testIsSatisfiedByLastDayOfMonth() throws Exception {
        Calendar cal = Calendar.getInstance();

        // Test months with 31 days
        CronExpression cronExpression = new CronExpression("0 15 10 L * ? 2005");
        cal.set(2005, Calendar.DECEMBER, 31, 10, 15, 0); // December has 31 days
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 30, 10, 15, 0); // Not the last day
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test months with 30 days
        cronExpression = new CronExpression("0 15 10 L * ? 2005");
        cal.set(2005, Calendar.SEPTEMBER, 30, 10, 15, 0); // September has 30 days
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.SEPTEMBER, 29, 10, 15, 0); // Not the last day
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test February (non-leap year)
        cronExpression = new CronExpression("0 15 10 L 2 ? 2005");
        cal.set(2005, Calendar.FEBRUARY, 28, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.FEBRUARY, 27, 10, 15, 0); // Not the last day
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test February (leap year)
        cronExpression = new CronExpression("0 15 10 L 2 ? 2004");
        cal.set(2004, Calendar.FEBRUARY, 29, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2004, Calendar.FEBRUARY, 28, 10, 15, 0); // Not the last day
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
    }

    @Test
    void testIsSatisfiedByLastDayOfMonthWithOffset() throws Exception {
        Calendar cal = Calendar.getInstance();

        // Test months with 31 days
        CronExpression cronExpression = new CronExpression("0 15 10 L-2 * ? 2005");
        cal.set(2005, Calendar.DECEMBER, 29, 10, 15, 0); // December has 31 days, L-2 = 29th
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 28, 10, 15, 0); // Not L-2
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 30, 10, 15, 0); // Not L-2
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.DECEMBER, 31, 10, 15, 0); // Not L-2
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test months with 30 days
        cronExpression = new CronExpression("0 15 10 L-1 * ? 2005");
        cal.set(2005, Calendar.SEPTEMBER, 29, 10, 15, 0); // September has 30 days, L-1 = 29th
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.SEPTEMBER, 27, 10, 15, 0); // Not L-1
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.SEPTEMBER, 28, 10, 15, 0); // Not L-1
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.SEPTEMBER, 30, 10, 15, 0); // Not L-1
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test February (non-leap year)
        cronExpression = new CronExpression("0 15 10 L-3 2 ? 2005");
        cal.set(2005, Calendar.FEBRUARY, 25, 10, 15, 0); // February has 28 days in 2005, L-3 = 25th
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.FEBRUARY, 24, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.FEBRUARY, 26, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2005, Calendar.FEBRUARY, 28, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        // Test February (leap year)
        cronExpression = new CronExpression("0 15 10 L-3 2 ? 2000");
        cal.set(2000, Calendar.FEBRUARY, 26, 10, 15, 0); // February has 29 days in 2000, L-3 = 26th
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2000, Calendar.FEBRUARY, 25, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2000, Calendar.FEBRUARY, 27, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2000, Calendar.FEBRUARY, 29, 10, 15, 0); // Not L-3
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
    }

    @Test
    void testLastDayOffset() throws Exception {
        CronExpression cronExpression = new CronExpression("0 15 10 L-2 * ? 2010");
        
        Calendar cal = Calendar.getInstance();
        
        cal.set(2010, Calendar.OCTOBER, 29, 10, 15, 0); // last day - 2
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 28, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.FEBRUARY, 26, 10, 15, 0); // last day - 2 for February
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.FEBRUARY, 25, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.JUNE, 28, 10, 15, 0); // last day - 2 for June
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.JUNE, 27, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cronExpression = new CronExpression("0 15 10 L-5W * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 26, 10, 15, 0); // last day - 5
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 25, 10, 15, 0); // not last day - 5
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.OCTOBER, 27, 10, 15, 0); // not last day - 5
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.SEPTEMBER, 24, 10, 15, 0); // last day - 5 (September has 30 days)
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.SEPTEMBER, 23, 10, 15, 0); // not last day - 5
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.SEPTEMBER, 25, 10, 15, 0); // not last day - 5
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cronExpression = new CronExpression("0 15 10 L-1 * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 30, 10, 15, 0); // last day - 1
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cronExpression = new CronExpression("0 15 10 L-1W * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 29, 10, 15, 0); // nearest weekday to last day - 1 (29th is a friday in 2010)
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cronExpression = new CronExpression("0 15 10 1,L * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 1, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 31, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 30, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.FEBRUARY, 1, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.FEBRUARY, 28, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.FEBRUARY, 27, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));

        cronExpression = new CronExpression("0 15 10 L-1W,L-1 * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 29, 10, 15, 0); // nearest weekday to last day - 1 (29th is a friday in 2010)
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 30, 10, 15, 0); // last day - 1
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.FEBRUARY, 26, 10, 15, 0); // nearest weekday to last day - 1 (26th is a friday in 2010)
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.FEBRUARY, 27, 10, 15, 0); // last day - 1
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cronExpression = new CronExpression("0 15 10 2W,16 * ? 2010");
        
        cal.set(2010, Calendar.OCTOBER, 1, 10, 15, 0); // nearest weekday to the 2nd of the month (1st is a friday in 2010)
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 2, 10, 15, 0);
        assertFalse(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.OCTOBER, 16, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
        
        cal.set(2010, Calendar.NOVEMBER, 2, 10, 15, 0); // 2nd is a Tuesday in November 2010
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));

        cal.set(2010, Calendar.NOVEMBER, 16, 10, 15, 0);
        assertTrue(cronExpression.isSatisfiedBy(cal.getTime()));
    }

    /*
     * QUARTZ-571: Showing that expressions with months correctly serialize.
     */
    @Test
    void testQuartz571() throws Exception {
        CronExpression cronExpression = new CronExpression("19 15 10 4 Apr ? ");

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ObjectOutputStream oos = new ObjectOutputStream(baos);
        oos.writeObject(cronExpression);
        ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray());
        ObjectInputStream ois = new ObjectInputStream(bais);
        CronExpression newExpression = (CronExpression) ois.readObject();

        assertEquals(newExpression.getCronExpression(), cronExpression.getCronExpression());

        // if broken, this will throw an exception
        newExpression.getNextValidTimeAfter(new Date());
    }

    /**
     * QTZ-259 : last day offset causes repeating fire time
     * 
     */
    @Test
 	void testQtz259() throws Exception {
 		CronScheduleBuilder schedBuilder = CronScheduleBuilder.cronSchedule("0 0 0 L-2 * ? *");
 		Trigger trigger = TriggerBuilder.newTrigger().withIdentity("test").withSchedule(schedBuilder).build();
 				
 		int i = 0;
 		Date previousDate = trigger.getFireTimeAfter(new Date());
 		while (++i < 26) {
 			Date date = trigger.getFireTimeAfter(previousDate);
 			System.out.println("fireTime: " + date + ", previousFireTime: " + previousDate);
            assertNotEquals(previousDate, date, "Next fire time is the same as previous fire time!");
 			previousDate = date;
 		}
 	}
    
    /**
     * QTZ-259 : last day offset causes repeating fire time
     * 
     */
    @Test
 	void testQtz259LW() throws Exception {
 		CronScheduleBuilder schedBuilder = CronScheduleBuilder.cronSchedule("0 0 0 LW * ? *");
 		Trigger trigger = TriggerBuilder.newTrigger().withIdentity("test").withSchedule(schedBuilder).build();
 				
 		int i = 0;
 		Date pdate = trigger.getFireTimeAfter(new Date());
 		while (++i < 26) {
 			Date date = trigger.getFireTimeAfter(pdate);
 			System.out.println("fireTime: " + date + ", previousFireTime: " + pdate);
            assertNotEquals(pdate, date, "Next fire time is the same as previous fire time!");
 			pdate = date;
 		}
 	}
 	
    /*
     * QUARTZ-574: Showing that storeExpressionVals correctly calculates the month number
     */
    @Test
    void testQuartz574() {
        try {
            new CronExpression("* * * * Foo ? ");
            fail("Expected ParseException did not fire for nonexistent month");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Invalid Month value:"),
                    "Incorrect ParseException thrown");
        }

        try {
            new CronExpression("* * * * Jan-Foo ? ");
            fail("Expected ParseException did not fire for nonexistent month");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Invalid Month value:"),
                    "Incorrect ParseException thrown");
        }
    }

    @Test
    void testQuartz621() {
        try {
            new CronExpression("0 0 * * * *");
            fail("Expected ParseException did not fire for wildcard day-of-month and day-of-week");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Support for specifying both a day-of-week AND a day-of-month parameter is not implemented."),
                    "Incorrect ParseException thrown");
        }
        try {
            new CronExpression("0 0 * 4 * *");
            fail("Expected ParseException did not fire for specified day-of-month and wildcard day-of-week");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Support for specifying both a day-of-week AND a day-of-month parameter is not implemented."),
                    "Incorrect ParseException thrown");
        }
        try {
            new CronExpression("0 0 * * * 4");
            fail("Expected ParseException did not fire for wildcard day-of-month and specified day-of-week");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Support for specifying both a day-of-week AND a day-of-month parameter is not implemented."),
                    "Incorrect ParseException thrown");
        }
    }

    @Test
    void testQuartz640() throws ParseException {
        try {
            new CronExpression("0 43 9 ? * SAT,SUN,L");
            fail("Expected ParseException did not fire for L combined with other days of the week");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Support for specifying 'L' with other days of the week is not implemented"),
                    "Incorrect ParseException thrown");
        }
        try {
            new CronExpression("0 43 9 ? * 6,7,L");
            fail("Expected ParseException did not fire for L combined with other days of the week");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("Support for specifying 'L' with other days of the week is not implemented"),
                    "Incorrect ParseException thrown");
        }
        try {
            new CronExpression("0 43 9 ? * 5L");
        } catch(ParseException pe) {
            fail("Unexpected ParseException thrown for supported '5L' expression.");
        }
    }

    @Test
    void testQtz96() throws ParseException {
        try {
            new CronExpression("0/5 * * 32W 1 ?");
            fail("Expected ParseException did not fire for W with value larger than 31");
        } catch(ParseException pe) {
            assertTrue(pe.getMessage().startsWith("The 'W' option does not make sense with values larger than"),
                    "Incorrect ParseException thrown");
        }
    }

    @Test
    void testQtz1439() {
        try {
            CronExpression ce = new CronExpression("0/5 * * 10 1 ? *");
            ce = new CronExpression("0/5 * * 10 12 ? *");
        } catch(ParseException pe) {
            fail("Unexpected ParseException thrown for supported expression.");
        }
    }

    @Test
    void testQtz395_CopyConstructorMustPreserveTimeZone () throws ParseException {
        TimeZone nonDefault = TimeZone.getTimeZone("Europe/Brussels");
        if (nonDefault.equals(TimeZone.getDefault())) {
            nonDefault = EST_TIME_ZONE;
        }
        CronExpression cronExpression = new CronExpression("0 15 10 * * ? 2005");
        cronExpression.setTimeZone(nonDefault);

        CronExpression copyCronExpression = new CronExpression(cronExpression);
        assertEquals(nonDefault, copyCronExpression.getTimeZone());
    }

    // Issue #58
    @Test
    void testSecRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("/120 0 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0/120 0 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("/ 0 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0/ 0 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 5
        try {
            new CronExpression("/60 0 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 60", e.getMessage());
        }
    }


    // Issue #58
    @Test
    void testMinRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("0 /120 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0 0/120 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("0 / 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0 0/ 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 5
        try {
            new CronExpression("0 /60 8-18 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 60 : 60", e.getMessage());
        }
    }

    // Issue #58
    @Test
    void testHourRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("0 0 /120 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 24 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0 0 0/120 ? * 2-6");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 24 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("0 0 / ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0 0 0/ ? * 2-6");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 5
        try {
            new CronExpression("0 0 /24 ? * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 24 : 24", e.getMessage());
        }
    }

    // Issue #58
    @Test
    void testDayOfMonthRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("0 0 0 /120 * 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 31 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0 0 0 0/120 * 2-6");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 31 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("0 0 0 / * 2-6");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0 0 0 0/ * 2-6");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }
    }

    // Issue #58
    @Test
    void testMonthRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("0 0 0 ? /120 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 12 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0 0 0 ? 0/120 2-6");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 12 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("0 0 0 ? / 2-6");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0 0 0 ? 0/ 2-6");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 5
        try {
            new CronExpression("0 0 0 ? /13 2-6");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 12 : 13", e.getMessage());
        }
    }



    // Issue #58
    @Test
    void testDayOfWeekRangeIntervalAfterSlash() throws Exception {
        // Test case 1
        try {
            new CronExpression("0 0 0 ? * /120");
            fail("Cron did not validate bad range interval in '_blank/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 7 : 120", e.getMessage());
        }

        // Test case 2
        try {
            new CronExpression("0 0 0 ? * 0/120");
            fail("Cron did not validate bad range interval in in '0/xxx' form");
        } catch (ParseException e) {
            assertEquals("Increment >= 7 : 120", e.getMessage());
        }

        // Test case 3
        try {
            new CronExpression("0 0 0 ? * /");
            fail("Cron did not validate bad range interval in '_blank/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }

        // Test case 4
        try {
            new CronExpression("0 0 0 ? * 0/");
            fail("Cron did not validate bad range interval in '0/_blank'");
        } catch (ParseException e) {
            assertEquals("'/' must be followed by an integer.", e.getMessage());
        }
    }

    @Test
    public void testGetTimeBefore() throws ParseException {
        long now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        int year = cal.get(Calendar.YEAR);

        Object[][] tests = {
            { "* * * * * ? *", 1000L },
            { "0 * * * * ? *", 60 * 1000L },
            { "0/15 * * * * ? *", 15 * 1000L },
            { "0 0 5 * * ? *", 24 * 60 * 60 * 1000L },
            { "0 0 0 * * ? *", 24 * 60 * 60 * 1000L },
            { "0/30 1 2 * * ? *", 24 * 60 * 60 * 1000L - 30000L, 30000L },
            { "* * * * * ? " + (year + 2) },
            { "* * * * * ? " + (year - 2), 24 * 60 * 60 * 1000L - 30000L, 30000L },
        };
        for (Object[] test : tests) {
            String expression = (String)test[0];
            long interval1 = test.length > 1 ? (long)test[1] : -1;
            long interval2 = test.length > 2 ? (long)test[2] : interval1;
            CronExpression exp = new CronExpression(expression);
            Date after = exp.getTimeAfter(new Date(now));
            if (after == null) { // matches only in the past
                Date before = exp.getTimeBefore(new Date(now));
                assertNotNull(before, "expression " + expression);
            } else if (interval1 < 0) { // matches only in the future
                Date before = exp.getTimeBefore(after);
                assertNull(before, "expression " + expression);
            } else { // matches at fixed intervals
                Date before = exp.getTimeBefore(after);
                Date after2 = exp.getTimeAfter(after);
                assertEquals(interval1, after.getTime() - before.getTime(), "expression " + expression);
                assertEquals(interval2, after2.getTime() - after.getTime(), "expression " + expression);
            }
        }
    }

    @Test
    public void testIsValidExpression() throws Exception {

        assertTrue(CronExpression.isValidExpression("* * * * * ?"));
        assertTrue(CronExpression.isValidExpression("0 * 5 * * ?"));
        assertTrue(CronExpression.isValidExpression("0 15 10 L-1W,L-1 * ? 2010"));
        assertFalse(CronExpression.isValidExpression("Ralf 30 * * * ?"));
        assertFalse(CronExpression.isValidExpression("0 30 Ralf * * ?"));
        assertFalse(CronExpression.isValidExpression("kilroy was here"));
        assertFalse(CronExpression.isValidExpression("L 30 * * * ?"));
    }

    // Issue #732
    @Test
    void testNamedMonthAndDayOfWeekIncrementsMatchNumericForm() throws Exception {
        assertEquals(
                new CronExpression("0 0 19 1 6/3 ?").getExpressionSummary(),
                new CronExpression("0 0 19 1 JUN/3 ?").getExpressionSummary());
        assertEquals(
                new CronExpression("0 0 19 1 6-12/2 ?").getExpressionSummary(),
                new CronExpression("0 0 19 1 JUN-DEC/2 ?").getExpressionSummary());
        assertEquals(
                new CronExpression("0 0 19 ? * 2/3").getExpressionSummary(),
                new CronExpression("0 0 19 ? * MON/3").getExpressionSummary());
        assertEquals(
                new CronExpression("0 0 19 ? * 2-6/2").getExpressionSummary(),
                new CronExpression("0 0 19 ? * MON-FRI/2").getExpressionSummary());
    }

    // Issues #776, #534, #254
    @Test
    void testMalformedTrailingCharactersAreRejected() {
        String[] invalidExpressions = {
                "0 0 13 ? * MONDAY",
                "0 0 13 ? * MON12345",
                "0 0 13 ? * MONabc-THURS345",
                "0 0 13 ? * MONabc,WEDSfdd,SUN345",
                "0 0 13 ? FEB MON123",
                "0 0 13 ? FEB123 MON",
                "0 15 10 ? * MON-Fri_BATMAN",
                "10 59 4RR * * ?",
                "10 59 4R * * ?",
                "0 15 10 ? * MON#2X",
                "0 15 10 L-1WX * ? 2010",
                "0 15 10 4WX * ? 2010",
                "0 0 0 1 JUN/3X ?",
                "0 0 0 1 1 ? 2020/2X"
        };
        for (String expression : invalidExpressions) {
            assertFalse(CronExpression.isValidExpression(expression),
                    "Expected expression to be invalid: " + expression);
        }
    }

    // Issue #832
    @Test
    void testInternalWildcardValuesAreNotAcceptedAsInput() {
        assertFalse(CronExpression.isValidExpression("99 24 15 ? * *"));
        assertFalse(CronExpression.isValidExpression("98 24 15 ? * *"));
        assertTrue(CronExpression.isValidExpression("0 0 15 ? * *"));
    }

    @Test
    public void test1420() throws Exception {

        // seconds minute hours day-of-month month day-of-week year

        CronExpression expFirstWeekdayOfTheMonth = new CronExpression("0 0 0 1W * ?");
        CronExpression expLastDayOfMonth = new CronExpression("59 59 23 L * ?");

        assertTrue(CronExpression.isValidExpression(expFirstWeekdayOfTheMonth.getCronExpression()));
        assertTrue(CronExpression.isValidExpression(expLastDayOfMonth.getCronExpression()));

        List<Date> correctFireTimes = new ArrayList<>();

        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(2025, Calendar.DECEMBER, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JANUARY, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.FEBRUARY, 2, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.MARCH, 2, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.APRIL, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.MAY, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JUNE, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JULY, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.AUGUST, 3, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.SEPTEMBER, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.OCTOBER, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.NOVEMBER, 2, 0, 0, 0);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.DECEMBER, 1, 0, 0, 0);
        correctFireTimes.add(cal.getTime());

        cal.set(2025, Calendar.NOVEMBER, 18, 10, 15, 0);
        Date lTime = cal.getTime();

        // test correct computed dates for first weekdays days of month
        for(int i=0; i < 13; i++) {
            Date nTime = expFirstWeekdayOfTheMonth.getTimeAfter(lTime);
            assertEquals(correctFireTimes.get(i), nTime);
            lTime = nTime;
        }

        correctFireTimes.clear();

        cal.set(2025, Calendar.NOVEMBER, 30, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2025, Calendar.DECEMBER, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JANUARY, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.FEBRUARY, 28, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.MARCH, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.APRIL, 30, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.MAY, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JUNE, 30, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.JULY, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.AUGUST, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.SEPTEMBER, 30, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.OCTOBER, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.NOVEMBER, 30, 23, 59, 59);
        correctFireTimes.add(cal.getTime());
        cal.set(2026, Calendar.DECEMBER, 31, 23, 59, 59);
        correctFireTimes.add(cal.getTime());

        cal.set(2025, Calendar.NOVEMBER, 18, 10, 15, 0);
        lTime = cal.getTime();

        // test correct computed dates for last days of month
        for(int i=0; i < 14; i++) {
            Date nTime = expLastDayOfMonth.getTimeAfter(lTime);
            assertEquals(correctFireTimes.get(i), nTime);
            lTime = nTime;
        }
    }

    @Test
    public void testMultipleNthDaysOfWeek() throws Exception {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        CronExpression cronExpression = new CronExpression("0 1 0 ? * 7#1,7#3");
        cronExpression.setTimeZone(utc);

        Date firstSaturday = cronExpression.getTimeAfter(Date.from(Instant.parse("2026-01-01T00:00:00Z")));
        assertEquals(Instant.parse("2026-01-03T00:01:00Z"), firstSaturday.toInstant());

        Date thirdSaturday = cronExpression.getTimeAfter(firstSaturday);
        assertEquals(Instant.parse("2026-01-17T00:01:00Z"), thirdSaturday.toInstant());

        Date firstSaturdayInFebruary = cronExpression.getTimeAfter(thirdSaturday);
        assertEquals(Instant.parse("2026-02-07T00:01:00Z"), firstSaturdayInFebruary.toInstant());
        assertEquals(Instant.parse("2026-02-21T00:01:00Z"),
                cronExpression.getTimeAfter(firstSaturdayInFebruary).toInstant());
    }

    @Test
    public void testMultipleNthDaysSkipMissingFifthOccurrence() throws Exception {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        CronExpression cronExpression = new CronExpression("0 1 0 ? * 7#1,7#5");
        cronExpression.setTimeZone(utc);

        Date firstSaturdayInFebruary = cronExpression.getTimeAfter(
                Date.from(Instant.parse("2026-02-01T00:00:00Z")));
        assertEquals(Instant.parse("2026-02-07T00:01:00Z"), firstSaturdayInFebruary.toInstant());

        Date firstSaturdayInMarch = cronExpression.getTimeAfter(firstSaturdayInFebruary);
        assertEquals(Instant.parse("2026-03-07T00:01:00Z"), firstSaturdayInMarch.toInstant());
        Date firstSaturdayInApril = cronExpression.getTimeAfter(firstSaturdayInMarch);
        assertEquals(Instant.parse("2026-04-04T00:01:00Z"), firstSaturdayInApril.toInstant());
        Date firstSaturdayInMay = cronExpression.getTimeAfter(firstSaturdayInApril);
        assertEquals(Instant.parse("2026-05-02T00:01:00Z"), firstSaturdayInMay.toInstant());
        assertEquals(Instant.parse("2026-05-30T00:01:00Z"),
                cronExpression.getTimeAfter(firstSaturdayInMay).toInstant());
    }

    @Test
    public void testMultipleNthDaysOfWeekAreReturnedInDateOrder() throws Exception {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        CronExpression cronExpression = new CronExpression("0 1 0 ? * 7#1,2#2");
        cronExpression.setTimeZone(utc);

        Date afterFirstSaturday = Date.from(Instant.parse("2026-08-01T00:02:00Z"));
        assertEquals(Instant.parse("2026-08-10T00:01:00Z"),
                cronExpression.getTimeAfter(afterFirstSaturday).toInstant());
    }

    @Test
    public void testMultipleNamedNthDaysOfWeek() throws Exception {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        CronExpression cronExpression = new CronExpression("0 1 0 ? * SAT#1,SAT#3");
        cronExpression.setTimeZone(utc);

        assertEquals(Instant.parse("2026-01-03T00:01:00Z"),
                cronExpression.getTimeAfter(Date.from(Instant.parse("2026-01-01T00:00:00Z"))).toInstant());
    }

    @Test
    public void testMultipleNthDaysOfWeekAreRebuiltAfterSerialization() throws Exception {
        CronExpression cronExpression = new CronExpression("0 1 0 ? * 7#1,7#3");
        cronExpression.setTimeZone(TimeZone.getTimeZone("UTC"));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(cronExpression);
        }

        CronExpression deserialized;
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            deserialized = (CronExpression) input.readObject();
        }

        assertEquals(Instant.parse("2026-01-03T00:01:00Z"),
                deserialized.getTimeAfter(Date.from(Instant.parse("2026-01-01T00:00:00Z"))).toInstant());
        assertEquals(Instant.parse("2026-01-17T00:01:00Z"),
                deserialized.getTimeAfter(Date.from(Instant.parse("2026-01-03T00:01:00Z"))).toInstant());
    }

    @Test
    public void testMultipleNthDaysCannotBeMixedWithPlainWeekdays() {
        assertFalse(CronExpression.isValidExpression("0 1 0 ? * 7#1,2"));
    }

    @Test
    public void testMultipleNthDaysExpressionSummary() throws Exception {
        CronExpression cronExpression = new CronExpression("0 1 0 ? * 7#1,7#3");
        assertTrue(cronExpression.getExpressionSummary().contains("NthDayOfWeek: 7#1,7#3\n"));

        CronExpression singleNthDay = new CronExpression("0 1 0 ? * 7#3");
        assertTrue(singleNthDay.getExpressionSummary().contains("NthDayOfWeek: 3\n"));
    }

    @Test
    public void testGetTimeAfterDuringDstFallBackOverlap() throws Exception {
        // https://github.com/quartz-scheduler/quartz/issues/1138
        // Africa/Casablanca ended DST on 2025-02-23 at 03:00+01:00 and fell back
        // to 02:00+00:00, so local wall times in [02:00, 03:00) occurred twice that day.
        TimeZone timeZone = TimeZone.getTimeZone("Africa/Casablanca");
        CronExpression cronExpression = new CronExpression("29 5 2 23 2 ? 2025");
        cronExpression.setTimeZone(timeZone);

        // 02:45:10 at the first (+01:00) occurrence of the overlapping wall time
        Date afterTime = Date.from(Instant.parse("2025-02-23T01:45:10Z"));
        Calendar afterTimeCalendar = Calendar.getInstance(timeZone);
        afterTimeCalendar.setTime(afterTime);
        assertEquals(2, afterTimeCalendar.get(Calendar.HOUR_OF_DAY));
        assertEquals(45, afterTimeCalendar.get(Calendar.MINUTE));

        Date nextFireTime = cronExpression.getTimeAfter(afterTime);

        // the fire time is the second (+00:00) occurrence of 02:05:29 local time
        assertNotNull(nextFireTime);
        assertEquals(Instant.parse("2025-02-23T02:05:29Z"), nextFireTime.toInstant());
    }

    @Test
    public void testGetTimeAfterDuringDstFallBackOverlapUsEastern() throws Exception {
        // US/Eastern ended DST on 2025-11-02 at 02:00-04:00 and fell back to
        // 01:00-05:00, so local wall times in [01:00, 02:00) occurred twice that day.
        TimeZone timeZone = TimeZone.getTimeZone("US/Eastern");
        CronExpression cronExpression = new CronExpression("0 30 1 2 11 ? 2025");
        cronExpression.setTimeZone(timeZone);

        // 01:45 at the first (-04:00) occurrence of the overlapping wall time
        Date afterTime = Date.from(Instant.parse("2025-11-02T05:45:00Z"));

        Date nextFireTime = cronExpression.getTimeAfter(afterTime);

        // the fire time is the second (-05:00) occurrence of 01:30 local time
        assertNotNull(nextFireTime);
        assertEquals(Instant.parse("2025-11-02T06:30:00Z"), nextFireTime.toInstant());
    }

    @Test
    public void testGetTimeAfterDuringDstFallBackNonOneHourShifts() throws Exception {
        // A 30 minute fall-back shift (Australia/Lord_Howe +11:00 -> +10:30 on
        // 2025-04-06) and a two hour shift (Antarctica/Troll +02:00 -> +00:00 on
        // 2025-10-26) must both return the second occurrence of the fire time.
        TimeZone lordHowe = TimeZone.getTimeZone("Australia/Lord_Howe");
        CronExpression halfHourShift = new CronExpression("0 45 1 6 4 ? 2025");
        halfHourShift.setTimeZone(lordHowe);
        Date afterHalfHour = Date.from(Instant.parse("2025-04-05T14:50:00Z"));
        Date nextHalfHour = halfHourShift.getTimeAfter(afterHalfHour);
        assertNotNull(nextHalfHour);
        assertEquals(Instant.parse("2025-04-05T15:15:00Z"), nextHalfHour.toInstant());

        TimeZone troll = TimeZone.getTimeZone("Antarctica/Troll");
        CronExpression twoHourShift = new CronExpression("0 15 2 26 10 ? 2025");
        twoHourShift.setTimeZone(troll);
        Date afterTwoHour = Date.from(Instant.parse("2025-10-26T01:45:00Z"));
        Date nextTwoHour = twoHourShift.getTimeAfter(afterTwoHour);
        // afterTime already skips the first occurrence of the repeated 02:15
        // local time (+02:00 = 00:15Z), so the expected fire time is the
        // intentionally selected later occurrence (+00:00 = 02:15Z)
        assertNotNull(nextTwoHour);
        assertEquals(Instant.parse("2025-10-26T02:15:00Z"), nextTwoHour.toInstant());
    }

    @Test
    public void testGetTimeAfterDuringDstFallBackAtMidnight() throws Exception {
        // America/Santiago falls back at midnight (2025-04-05 24:00 -03:00 ->
        // 23:00 -04:00), so the wall time 23:45 occurs twice across the day
        // boundary and the second occurrence lands on the next UTC date.
        TimeZone timeZone = TimeZone.getTimeZone("America/Santiago");
        CronExpression cronExpression = new CronExpression("0 45 23 5 4 ? 2025");
        cronExpression.setTimeZone(timeZone);

        Date afterTime = Date.from(Instant.parse("2025-04-05T02:50:00Z"));

        Date nextFireTime = cronExpression.getTimeAfter(afterTime);

        assertNotNull(nextFireTime);
        assertEquals(Instant.parse("2025-04-06T03:45:00Z"), nextFireTime.toInstant());
    }

    @Test
    public void testGetTimeAfterDuringDstSpringForwardGap() throws Exception {
        // US/Eastern started DST on 2025-03-09 at 02:00-05:00, jumping forward
        // to 03:00-04:00, so local wall times in [02:00, 03:00) never occurred.
        TimeZone timeZone = TimeZone.getTimeZone("US/Eastern");
        Date afterTime = Date.from(Instant.parse("2025-03-09T06:00:00Z"));

        // a fire time inside the gap is skipped and the next hour still fires
        CronExpression spanningHours = new CronExpression("0 30 2-3 9 3 ? 2025");
        spanningHours.setTimeZone(timeZone);
        Date nextFireTime = spanningHours.getTimeAfter(afterTime);
        assertNotNull(nextFireTime);
        assertEquals(Instant.parse("2025-03-09T07:30:00Z"), nextFireTime.toInstant());

        // a fire time only inside the gap does not fire at all
        CronExpression gapOnly = new CronExpression("0 30 2 9 3 ? 2025");
        gapOnly.setTimeZone(timeZone);
        assertNull(gapOnly.getTimeAfter(afterTime));
    }

    @Test
    void testYearRangeAboveMaximumIsRejected() {
        String expression = "0 0 0 1 1 ? 1-" + (CronExpression.MAX_YEAR + 1);
        ParseException ex = assertThrows(ParseException.class, () -> new CronExpression(expression));
        assertTrue(ex.getMessage().startsWith("Year must be between"), ex.getMessage());
    }

    @Test
    void testExplicitYearAboveMaximumIsRejected() {
        String expression = "0 0 0 1 1 ? " + (CronExpression.MAX_YEAR + 1);
        ParseException ex = assertThrows(ParseException.class, () -> new CronExpression(expression));
        assertTrue(ex.getMessage().startsWith("Year must be between"), ex.getMessage());
    }

    @Test
    void testYearAtMaximumIsAccepted() throws Exception {
        CronExpression cronExpression = new CronExpression("0 0 0 1 1 ? " + CronExpression.MAX_YEAR);
        assertNotNull(cronExpression.getNextValidTimeAfter(new Date()));
    }

    // execute with version number to generate a new version's serialized form
    public static void main(String[] args) throws Exception {
        new CronExpressionTest().writeJobDataFile("1.5.2");
    }

}

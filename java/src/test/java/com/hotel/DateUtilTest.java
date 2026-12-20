package com.hotel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hotel.util.ApiException;
import com.hotel.util.DateUtil;
import org.junit.jupiter.api.Test;

class DateUtilTest {
    @Test
    void epochStartsOnThursday() {
        assertEquals(0, DateUtil.parse("1970-01-01"));
        assertEquals(3, DateUtil.dayOfWeek(0));
    }

    @Test
    void roundTripsAcrossLeapYears() {
        for (String s : new String[] {"2024-02-29", "2000-02-29", "2027-12-31", "2100-03-01", "1999-01-01"}) {
            assertEquals(s, DateUtil.format(DateUtil.parse(s)));
        }
        assertEquals(1, DateUtil.parse("2024-03-01") - DateUtil.parse("2024-02-29"));
    }

    @Test
    void knownWeekdays() {
        assertEquals(0, DateUtil.dayOfWeek(DateUtil.parse("2027-03-01")));
        assertEquals(3, DateUtil.dayOfWeek(DateUtil.parse("2024-02-29")));
    }

    @Test
    void weekendNightsAreFridayAndSaturday() {
        assertFalse(DateUtil.isWeekendNight(DateUtil.parse("2027-03-04")));
        assertTrue(DateUtil.isWeekendNight(DateUtil.parse("2027-03-05")));
        assertTrue(DateUtil.isWeekendNight(DateUtil.parse("2027-03-06")));
        assertFalse(DateUtil.isWeekendNight(DateUtil.parse("2027-03-07")));
    }

    @Test
    void rejectsInvalidDates() {
        for (String s : new String[] {"2027-02-30", "2027-13-01", "27-01-01", "2027/01/01", "abcd-ef-gh", "", null}) {
            assertThrows(ApiException.class, () -> DateUtil.parse(s));
        }
    }
}

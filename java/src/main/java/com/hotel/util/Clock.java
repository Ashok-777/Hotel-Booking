package com.hotel.util;

/**
 * Source of "today". The browser passes the visitor's local date on every
 * call, so bookings follow the user's timezone; tests can fix any date.
 */
public class Clock {
    private int today;

    public Clock() {
        this.today = (int) (System.currentTimeMillis() / 86400000L);
    }

    public int today() {
        return today;
    }

    public void setToday(String iso) {
        this.today = DateUtil.parse(iso);
    }

    public void setTodayEpoch(int epochDay) {
        this.today = epochDay;
    }

    public long now() {
        return System.currentTimeMillis();
    }
}

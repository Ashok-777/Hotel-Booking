package com.hotel.util;

/** All money is stored as whole minor units (paise/cents) in a long. */
public final class Money {
    private Money() {
    }

    /** amount * percent / 100, rounded half up (for non-negative amounts). */
    public static long percent(long amount, int percent) {
        return (amount * percent + 50) / 100;
    }

    /** Formats minor units as a plain decimal such as 1234.50. */
    public static String plain(long minor) {
        long abs = Math.abs(minor);
        long frac = abs % 100;
        return (minor < 0 ? "-" : "") + (abs / 100) + "." + (frac < 10 ? "0" : "") + frac;
    }
}

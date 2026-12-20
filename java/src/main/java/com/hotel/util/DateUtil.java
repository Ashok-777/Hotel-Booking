package com.hotel.util;

/**
 * Calendar-date helper that works on "epoch days" (days since 1970-01-01).
 * It does not use java.time so it compiles cleanly to JavaScript.
 */
public final class DateUtil {
    private DateUtil() {
    }

    /** Parses YYYY-MM-DD into epoch days. */
    public static int parse(String iso) {
        if (iso == null || iso.length() != 10 || iso.charAt(4) != '-' || iso.charAt(7) != '-') {
            throw new ApiException("VALIDATION", "Invalid date: use YYYY-MM-DD");
        }
        int y;
        int m;
        int d;
        try {
            y = Integer.parseInt(iso.substring(0, 4));
            m = Integer.parseInt(iso.substring(5, 7));
            d = Integer.parseInt(iso.substring(8, 10));
        } catch (NumberFormatException e) {
            throw new ApiException("VALIDATION", "Invalid date: use YYYY-MM-DD");
        }
        if (m < 1 || m > 12 || d < 1 || d > 31) {
            throw new ApiException("VALIDATION", "Invalid date: " + iso);
        }
        int days = daysFromCivil(y, m, d);
        if (!format(days).equals(iso)) {
            throw new ApiException("VALIDATION", "Invalid date: " + iso);
        }
        return days;
    }

    public static String format(int epochDay) {
        int[] c = civilFromDays(epochDay);
        return pad(c[0], 4) + "-" + pad(c[1], 2) + "-" + pad(c[2], 2);
    }

    /** 0 = Monday ... 6 = Sunday. */
    public static int dayOfWeek(int epochDay) {
        return ((epochDay + 3) % 7 + 7) % 7;
    }

    /** True for nights that start on Friday or Saturday. */
    public static boolean isWeekendNight(int epochDay) {
        int dow = dayOfWeek(epochDay);
        return dow == 4 || dow == 5;
    }

    private static String pad(int v, int width) {
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder();
        for (int i = s.length(); i < width; i++) {
            sb.append('0');
        }
        return sb.append(s).toString();
    }

    private static int daysFromCivil(int y, int m, int d) {
        int yy = m <= 2 ? y - 1 : y;
        int era = (yy >= 0 ? yy : yy - 399) / 400;
        int yoe = yy - era * 400;
        int doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    private static int[] civilFromDays(int z0) {
        int z = z0 + 719468;
        int era = (z >= 0 ? z : z - 146096) / 146097;
        int doe = z - era * 146097;
        int yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
        int y = yoe + era * 400;
        int doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        int mp = (5 * doy + 2) / 153;
        int d = doy - (153 * mp + 2) / 5 + 1;
        int m = mp < 10 ? mp + 3 : mp - 9;
        return new int[] {m <= 2 ? y + 1 : y, m, d};
    }
}

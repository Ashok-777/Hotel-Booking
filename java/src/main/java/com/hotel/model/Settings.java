package com.hotel.model;

import com.hotel.util.ApiException;
import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.Map;

/** Hotel-wide configuration. All percentages are whole numbers. */
public final class Settings {
    private String hotelName = "My Hotel";
    private String currency = "\u20B9";
    private int taxPercent = 12;
    private int weekendPercent = 15;
    private int highDemandPercent = 15;
    private int highDemandThreshold = 70;
    private int earlyBirdPercent = 5;
    private int earlyBirdDays = 30;
    private int gapDiscountPercent = 20;
    private int gapMaxNights = 2;
    private int refundFullDays = 7;
    private int refundHalfDays = 2;
    private int maxStayNights = 30;
    private String checkInTime = "14:00";
    private String checkOutTime = "11:00";

    public String getHotelName() {
        return hotelName;
    }

    public String getCurrency() {
        return currency;
    }

    public int getTaxPercent() {
        return taxPercent;
    }

    public int getWeekendPercent() {
        return weekendPercent;
    }

    public int getHighDemandPercent() {
        return highDemandPercent;
    }

    public int getHighDemandThreshold() {
        return highDemandThreshold;
    }

    public int getEarlyBirdPercent() {
        return earlyBirdPercent;
    }

    public int getEarlyBirdDays() {
        return earlyBirdDays;
    }

    public int getGapDiscountPercent() {
        return gapDiscountPercent;
    }

    public int getGapMaxNights() {
        return gapMaxNights;
    }

    public int getRefundFullDays() {
        return refundFullDays;
    }

    public int getRefundHalfDays() {
        return refundHalfDays;
    }

    public int getMaxStayNights() {
        return maxStayNights;
    }

    public void setHotelName(String hotelName) {
        this.hotelName = hotelName;
    }

    /** Applies the fields present in the request, validating each one. */
    public void update(Args a) {
        if (a.has("hotelName")) {
            String n = a.req("hotelName");
            if (n.length() > 60) {
                throw new ApiException("VALIDATION", "Hotel name is too long");
            }
            hotelName = n;
        }
        if (a.has("currency")) {
            currency = a.req("currency");
        }
        taxPercent = pct(a, "taxPercent", taxPercent, 0, 50);
        weekendPercent = pct(a, "weekendPercent", weekendPercent, 0, 100);
        highDemandPercent = pct(a, "highDemandPercent", highDemandPercent, 0, 100);
        highDemandThreshold = pct(a, "highDemandThreshold", highDemandThreshold, 1, 100);
        earlyBirdPercent = pct(a, "earlyBirdPercent", earlyBirdPercent, 0, 50);
        earlyBirdDays = pct(a, "earlyBirdDays", earlyBirdDays, 1, 365);
        gapDiscountPercent = pct(a, "gapDiscountPercent", gapDiscountPercent, 0, 80);
        gapMaxNights = pct(a, "gapMaxNights", gapMaxNights, 1, 7);
        refundFullDays = pct(a, "refundFullDays", refundFullDays, 0, 90);
        refundHalfDays = pct(a, "refundHalfDays", refundHalfDays, 0, 90);
        maxStayNights = pct(a, "maxStayNights", maxStayNights, 1, 90);
        if (refundHalfDays > refundFullDays) {
            throw new ApiException("VALIDATION", "Half-refund days cannot exceed full-refund days");
        }
        checkInTime = a.str("checkInTime", checkInTime);
        checkOutTime = a.str("checkOutTime", checkOutTime);
    }

    private static int pct(Args a, String key, int current, int min, int max) {
        if (!a.has(key)) {
            return current;
        }
        int v = a.integer(key, current);
        if (v < min || v > max) {
            throw new ApiException("VALIDATION", key + " must be between " + min + " and " + max);
        }
        return v;
    }

    public Map<String, Object> toMap() {
        return Json.obj("hotelName", hotelName, "currency", currency, "taxPercent", taxPercent,
                "weekendPercent", weekendPercent, "highDemandPercent", highDemandPercent,
                "highDemandThreshold", highDemandThreshold, "earlyBirdPercent", earlyBirdPercent,
                "earlyBirdDays", earlyBirdDays, "gapDiscountPercent", gapDiscountPercent,
                "gapMaxNights", gapMaxNights, "refundFullDays", refundFullDays,
                "refundHalfDays", refundHalfDays, "maxStayNights", maxStayNights,
                "checkInTime", checkInTime, "checkOutTime", checkOutTime);
    }

    public static Settings fromArgs(Args a) {
        Settings s = new Settings();
        s.update(a);
        return s;
    }
}

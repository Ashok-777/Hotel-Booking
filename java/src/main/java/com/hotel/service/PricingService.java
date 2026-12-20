package com.hotel.service;

import com.hotel.model.PriceLine;
import com.hotel.model.Room;
import com.hotel.model.RoomType;
import com.hotel.model.Settings;
import com.hotel.repo.Repository;
import com.hotel.util.Money;
import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based dynamic pricing. Every price is explained line by line:
 * base rate, weekend uplift, high-demand uplift, early-booking and gap-night
 * discounts, then tax.
 */
public class PricingService {
    private final Repository repo;

    public PricingService(Repository repo) {
        this.repo = repo;
    }

    /** True when the stay exactly fills a short orphan window between two bookings of that room. */
    public boolean isGapDeal(Room room, int in, int out, int ignoreBookingId) {
        Settings s = repo.state().getSettings();
        if (room == null || s.getGapDiscountPercent() <= 0) {
            return false;
        }
        int[] w = RoomCalendar.gapWindow(repo, room, in, out, ignoreBookingId);
        return w != null && w[0] == in && w[1] == out && (out - in) <= s.getGapMaxNights();
    }

    /**
     * Prices a stay of {@code type}. {@code room} may be null when the room is not known yet
     * (then no gap-night discount applies).
     */
    public Quote quote(RoomType type, Room room, int in, int out, int today, int ignoreBookingId) {
        Settings s = repo.state().getSettings();
        int nights = out - in;
        long base = type.getBasePrice();
        List<PriceLine> lines = new ArrayList<>();

        int active = RoomCalendar.activeRooms(repo, type.getId());
        int minLeft = active;
        int weekendNights = 0;
        int demandNights = 0;
        for (int day = in; day < out; day++) {
            if (com.hotel.util.DateUtil.isWeekendNight(day)) {
                weekendNights++;
            }
            int booked = RoomCalendar.bookedCount(repo, type.getId(), day, ignoreBookingId);
            if (active > 0 && booked * 100 >= s.getHighDemandThreshold() * active) {
                demandNights++;
            }
            minLeft = Math.min(minLeft, active - booked);
        }

        long subtotal = base * nights;
        lines.add(new PriceLine("Base rate x " + nights + (nights == 1 ? " night" : " nights"), subtotal, "base"));

        if (weekendNights > 0 && s.getWeekendPercent() > 0) {
            long amt = Money.percent(base, s.getWeekendPercent()) * weekendNights;
            subtotal += amt;
            lines.add(new PriceLine("Weekend rate (+" + s.getWeekendPercent() + "%) x " + weekendNights
                    + (weekendNights == 1 ? " night" : " nights"), amt, "surcharge"));
        }
        if (demandNights > 0 && s.getHighDemandPercent() > 0) {
            long amt = Money.percent(base, s.getHighDemandPercent()) * demandNights;
            subtotal += amt;
            lines.add(new PriceLine("High demand (+" + s.getHighDemandPercent() + "%) x " + demandNights
                    + (demandNights == 1 ? " night" : " nights"), amt, "surcharge"));
        }

        long net = subtotal;
        if (s.getEarlyBirdPercent() > 0 && in - today >= s.getEarlyBirdDays()) {
            long amt = Money.percent(subtotal, s.getEarlyBirdPercent());
            net -= amt;
            lines.add(new PriceLine("Early booking (-" + s.getEarlyBirdPercent() + "%)", -amt, "discount"));
        }
        boolean gap = isGapDeal(room, in, out, ignoreBookingId);
        long gapSavings = 0;
        if (gap) {
            gapSavings = Money.percent(subtotal, s.getGapDiscountPercent());
            net -= gapSavings;
            lines.add(new PriceLine("Gap-night deal (-" + s.getGapDiscountPercent() + "%)", -gapSavings, "discount"));
        }

        long tax = Money.percent(net, s.getTaxPercent());
        if (s.getTaxPercent() > 0) {
            lines.add(new PriceLine("Tax (" + s.getTaxPercent() + "%)", tax, "tax"));
        }
        return new Quote(nights, lines, net, tax, net + tax, gap, minLeft, weekendNights, demandNights, gapSavings);
    }
}

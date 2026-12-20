package com.hotel;

import static com.hotel.Fixture.d;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hotel.model.PriceLine;
import com.hotel.model.Room;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.service.Quote;
import org.junit.jupiter.api.Test;

/** Defaults: tax 12%, weekend +15%, high demand +15% at 70% full, early bird -5% at 30 days, gap -20%. */
class PricingServiceTest {
    private static final long PRICE = 100000; // 1000.00 in minor units

    private static boolean hasLine(Quote q, String prefix) {
        for (PriceLine l : q.getLines()) {
            if (l.getLabel().startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void weekdayStayIsBasePlusTax() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        Quote q = f.hotel.pricing.quote(t, r, d("2027-03-02"), d("2027-03-04"), Fixture.TODAY, 0);
        assertEquals(2, q.getNights());
        assertEquals(200000, q.getNet());
        assertEquals(24000, q.getTax());
        assertEquals(224000, q.getTotal());
        assertFalse(q.isGapDeal());
    }

    @Test
    void weekendNightsGetUplift() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        // Fri 5th and Sat 6th are weekend nights.
        Quote q = f.hotel.pricing.quote(t, r, d("2027-03-05"), d("2027-03-07"), Fixture.TODAY, 0);
        assertEquals(230000, q.getNet());
        assertEquals(257600, q.getTotal());
        assertTrue(hasLine(q, "Weekend rate"));
    }

    @Test
    void earlyBookingDiscountApplies() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        Quote q = f.hotel.pricing.quote(t, r, d("2027-04-05"), d("2027-04-06"), Fixture.TODAY, 0);
        assertEquals(95000, q.getNet());
        assertEquals(106400, q.getTotal());
        assertTrue(hasLine(q, "Early booking"));
    }

    @Test
    void highDemandUpliftWhenNightsAreFull() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-09");
        Quote q = f.hotel.pricing.quote(t, null, d("2027-03-08"), d("2027-03-09"), Fixture.TODAY, 0);
        assertEquals(115000, q.getNet());
        assertEquals(128800, q.getTotal());
        assertEquals(0, q.getMinRoomsLeft());
        assertTrue(hasLine(q, "High demand"));
        assertTrue(r.getId() > 0);
    }

    @Test
    void gapNightDealOnlyWhenStayFillsShortWindowExactly() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-10");
        f.book(g, t, "2027-03-12", "2027-03-15");

        Quote exact = f.hotel.pricing.quote(t, r, d("2027-03-10"), d("2027-03-12"), Fixture.TODAY, 0);
        assertTrue(exact.isGapDeal());
        assertEquals(40000, exact.getGapSavings());
        assertEquals(179200, exact.getTotal());

        Quote partial = f.hotel.pricing.quote(t, r, d("2027-03-10"), d("2027-03-11"), Fixture.TODAY, 0);
        assertFalse(partial.isGapDeal());
    }

    @Test
    void gapWindowLongerThanLimitIsNotADeal() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", PRICE, 2);
        Room r = f.room("101", t);
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-09");
        f.book(g, t, "2027-03-12", "2027-03-13");
        assertFalse(f.hotel.pricing.isGapDeal(r, d("2027-03-09"), d("2027-03-12"), 0));
    }
}

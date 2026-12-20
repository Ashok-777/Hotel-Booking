package com.hotel;

import static com.hotel.Fixture.d;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hotel.model.Booking;
import com.hotel.model.BookingStatus;
import com.hotel.model.Room;
import com.hotel.model.RoomStatus;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.model.WaitStatus;
import com.hotel.model.WaitlistEntry;
import com.hotel.util.ApiException;
import org.junit.jupiter.api.Test;

class BookingServiceTest {
    private static String codeOf(ApiException e) {
        return e.getCode();
    }

    @Test
    void overlappingBookingIsRejectedButBackToBackIsAllowed() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-10");

        ApiException e = assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-09", "2027-03-11"));
        assertEquals("NO_AVAILABILITY", codeOf(e));
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-07", "2027-03-09"));
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-08", "2027-03-10"));

        // Check-out day equals the next check-in day: allowed.
        Booking next = f.book(g, t, "2027-03-10", "2027-03-12");
        assertNotNull(next);
        Booking before = f.book(g, t, "2027-03-06", "2027-03-08");
        assertNotNull(before);
    }

    @Test
    void validationRules() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User g = f.guest("Asha");
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-02-27", "2027-03-02")); // past check-in
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-05", "2027-03-05")); // zero nights
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-06", "2027-03-05")); // reversed
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-05", "2027-05-05")); // too long
        assertThrows(ApiException.class, () -> f.hotel.bookings.book(g.getId(), t.getId(), 0, d("2027-03-05"),
                d("2027-03-06"), 5, "GUEST", "")); // over capacity
    }

    @Test
    void bestFitKeepsBookingsAdjacent() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        Room r101 = f.room("101", t);
        Room r102 = f.room("102", t);
        User g = f.guest("Asha");
        Booking first = f.hotel.bookings.book(g.getId(), t.getId(), r102.getId(), d("2027-03-08"), d("2027-03-10"), 1,
                "STAFF", "");
        assertEquals(r102.getId(), first.getRoomId());

        // Without best-fit the lowest room number (101) would win; adjacency should pick 102.
        Booking second = f.book(g, t, "2027-03-10", "2027-03-12");
        assertEquals(r102.getId(), second.getRoomId());
        assertTrue(r101.getId() != second.getRoomId());
    }

    @Test
    void gapDealIsPreferredAndAdvertised() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-10");
        f.book(g, t, "2027-03-12", "2027-03-14");
        assertEquals(1, f.hotel.bookings.gapDeals().size());

        Booking b = f.book(g, t, "2027-03-10", "2027-03-12");
        assertTrue(b.isGapDeal());
        assertEquals(0, f.hotel.bookings.gapDeals().size());
    }

    @Test
    void refundDependsOnHowCloseTheStayIs() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User g = f.guest("Asha");
        User staff = f.admin;

        Booking far = f.book(g, t, "2027-03-12", "2027-03-13"); // 11 days ahead
        long total = far.getTotal();
        f.hotel.bookings.cancel(far.getId(), g);
        assertEquals(total, far.getRefund());
        assertEquals(BookingStatus.CANCELLED, far.getStatus());

        Booking mid = f.book(g, t, "2027-03-05", "2027-03-06"); // 4 days ahead
        f.hotel.bookings.cancel(mid.getId(), staff);
        assertEquals(mid.getTotal() / 2, mid.getRefund());

        Booking late = f.book(g, t, "2027-03-02", "2027-03-03"); // 1 day ahead
        f.hotel.bookings.cancel(late.getId(), g);
        assertEquals(0, late.getRefund());
    }

    @Test
    void cancelRules() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User asha = f.guest("Asha");
        User ben = f.guest("Ben");
        Booking b = f.book(asha, t, "2027-03-12", "2027-03-13");

        assertEquals("FORBIDDEN", assertThrows(ApiException.class, () -> f.hotel.bookings.cancel(b.getId(), ben)).getCode());
        f.hotel.bookings.cancel(b.getId(), asha);
        assertEquals("STATE", assertThrows(ApiException.class, () -> f.hotel.bookings.cancel(b.getId(), asha)).getCode());
        // Cancelled nights are free again.
        assertNotNull(f.book(ben, t, "2027-03-12", "2027-03-13"));
    }

    @Test
    void modifyRepricesAndRejectsConflicts() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User asha = f.guest("Asha");
        User ben = f.guest("Ben");
        Booking mine = f.book(asha, t, "2027-03-08", "2027-03-09");
        f.book(ben, t, "2027-03-10", "2027-03-12");

        f.hotel.bookings.modify(mine.getId(), d("2027-03-08"), d("2027-03-10"), asha);
        assertEquals(2, mine.nights());
        assertEquals(224000, mine.getTotal());

        ApiException e = assertThrows(ApiException.class,
                () -> f.hotel.bookings.modify(mine.getId(), d("2027-03-08"), d("2027-03-11"), asha));
        assertEquals("NO_AVAILABILITY", e.getCode());
        assertEquals(2, mine.nights()); // unchanged
    }

    @Test
    void checkInAndCheckOutLifecycle() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        Room r = f.room("101", t);
        User g = f.guest("Asha");
        Booking later = f.book(g, t, "2027-03-03", "2027-03-05");
        assertEquals("STATE", assertThrows(ApiException.class, () -> f.hotel.bookings.checkIn(later.getId())).getCode());

        Booking now = f.book(g, t, "2027-03-01", "2027-03-03");
        f.hotel.bookings.checkIn(now.getId());
        assertEquals(BookingStatus.CHECKED_IN, now.getStatus());
        f.hotel.bookings.addExtra(now.getId(), "Minibar", 45000);
        assertEquals(now.getTotal() + 45000, now.grandTotal());
        assertThrows(ApiException.class, () -> f.hotel.bookings.addExtra(now.getId(), "Free", 0));

        // Early departure on the 2nd frees the last night.
        f.clock.setTodayEpoch(d("2027-03-02"));
        f.hotel.bookings.checkOut(now.getId());
        assertEquals(BookingStatus.CHECKED_OUT, now.getStatus());
        assertEquals(d("2027-03-02"), now.effectiveCheckOut());
        assertTrue(com.hotel.service.RoomCalendar.roomFree(f.hotel.repo, r, d("2027-03-02"), d("2027-03-03"), 0));
    }

    @Test
    void waitlistPromotesOldestWhenARoomFreesUp() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        f.room("101", t);
        User asha = f.guest("Asha");
        User ben = f.guest("Ben");
        User cara = f.guest("Cara");
        Booking held = f.book(asha, t, "2027-03-08", "2027-03-10");

        // Joining is refused while rooms are free.
        assertEquals("AVAILABLE", assertThrows(ApiException.class,
                () -> f.hotel.waitlist.join(ben.getId(), t.getId(), d("2027-03-20"), d("2027-03-21"), 1)).getCode());

        WaitlistEntry first = f.hotel.waitlist.join(ben.getId(), t.getId(), d("2027-03-08"), d("2027-03-10"), 1);
        WaitlistEntry second = f.hotel.waitlist.join(cara.getId(), t.getId(), d("2027-03-08"), d("2027-03-10"), 1);
        assertEquals("DUPLICATE", assertThrows(ApiException.class,
                () -> f.hotel.waitlist.join(ben.getId(), t.getId(), d("2027-03-08"), d("2027-03-10"), 1)).getCode());

        f.hotel.bookings.cancel(held.getId(), asha);

        assertEquals(WaitStatus.PROMOTED, first.getStatus());
        assertEquals(WaitStatus.WAITING, second.getStatus());
        Booking promoted = f.hotel.repo.booking(first.getBookingId());
        assertEquals(ben.getId(), promoted.getGuestId());
        assertEquals("WAITLIST", promoted.getSource());
        assertEquals(BookingStatus.CONFIRMED, promoted.getStatus());
        assertFalse(f.hotel.notifications.forUser(ben, 10).isEmpty());
    }

    @Test
    void maintenanceBlocksBookingsAndIsBlockedByLiveBookings() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        Room r = f.room("101", t);
        User g = f.guest("Asha");
        Booking b = f.book(g, t, "2027-03-08", "2027-03-10");

        assertEquals("STATE", assertThrows(ApiException.class,
                () -> f.hotel.catalog.setStatus(r.getId(), RoomStatus.MAINTENANCE)).getCode());
        f.hotel.bookings.cancel(b.getId(), g);
        f.hotel.catalog.setStatus(r.getId(), RoomStatus.MAINTENANCE);
        assertThrows(ApiException.class, () -> f.book(g, t, "2027-03-08", "2027-03-10"));
        f.hotel.catalog.setStatus(r.getId(), RoomStatus.ACTIVE);
        assertNotNull(f.book(g, t, "2027-03-08", "2027-03-10"));
    }

    @Test
    void catalogRules() {
        Fixture f = new Fixture();
        RoomType t = f.type("Deluxe", 100000, 2);
        Room r = f.room("101", t);
        assertEquals("DUPLICATE", assertThrows(ApiException.class, () -> f.room("101", t)).getCode());
        assertEquals("STATE", assertThrows(ApiException.class, () -> f.hotel.catalog.deleteType(t.getId())).getCode());
        User g = f.guest("Asha");
        f.book(g, t, "2027-03-08", "2027-03-10");
        assertEquals("STATE", assertThrows(ApiException.class, () -> f.hotel.catalog.deleteRoom(r.getId())).getCode());
        assertThrows(ApiException.class, () -> f.type("Bad", 0, 2));
        assertThrows(ApiException.class, () -> f.type("Bad", 1000, 99));
    }

    @Test
    void transactionRollsBackEverythingOnFailure() {
        Fixture f = new Fixture();
        int before = f.hotel.repo.state().getRoomTypes().size();
        assertThrows(IllegalStateException.class, () -> f.hotel.repo.inTransaction(() -> {
            f.type("Temp", 5000, 2);
            throw new IllegalStateException("boom");
        }));
        assertEquals(before, f.hotel.repo.state().getRoomTypes().size());
    }
}

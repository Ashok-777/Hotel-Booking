package com.hotel.service;

import com.hotel.model.Booking;
import com.hotel.model.BookingStatus;
import com.hotel.model.PriceLine;
import com.hotel.model.Role;
import com.hotel.model.Room;
import com.hotel.model.RoomStatus;
import com.hotel.model.RoomType;
import com.hotel.model.Settings;
import com.hotel.model.User;
import com.hotel.repo.Repository;
import com.hotel.util.ApiException;
import com.hotel.util.Clock;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;
import com.hotel.util.Money;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Booking rules: search, conflict-free booking with best-fit room assignment,
 * cancellation with tiered refunds, date changes, check-in/out and invoices.
 * Each public mutating call validates first and writes last, and the API layer
 * wraps it in a repository transaction so a failure never leaves half a booking.
 */
public class BookingService {
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final Repository repo;
    private final Clock clock;
    private final PricingService pricing;
    private final NotificationService notifications;
    private Runnable onInventoryFreed = new Runnable() {
        @Override
        public void run() {
        }
    };

    public BookingService(Repository repo, Clock clock, PricingService pricing, NotificationService notifications) {
        this.repo = repo;
        this.clock = clock;
        this.pricing = pricing;
        this.notifications = notifications;
    }

    public void setOnInventoryFreed(Runnable hook) {
        this.onInventoryFreed = hook;
    }

    // ---------------------------------------------------------------- validation

    public void validateStay(int in, int out, int guests) {
        Settings s = repo.state().getSettings();
        if (in < clock.today()) {
            throw new ApiException("VALIDATION", "Check-in cannot be in the past");
        }
        if (out <= in) {
            throw new ApiException("VALIDATION", "Check-out must be after check-in");
        }
        if (out - in > s.getMaxStayNights()) {
            throw new ApiException("VALIDATION", "Maximum stay is " + s.getMaxStayNights() + " nights");
        }
        if (guests < 1) {
            throw new ApiException("VALIDATION", "At least one guest is required");
        }
    }

    private RoomType requireType(int typeId, int guests) {
        RoomType t = repo.type(typeId);
        if (t == null) {
            throw new ApiException("NOT_FOUND", "Room type not found");
        }
        if (guests > t.getCapacity()) {
            throw new ApiException("VALIDATION", t.getName() + " sleeps up to " + t.getCapacity() + " guests");
        }
        return t;
    }

    // ---------------------------------------------------------------- search

    public List<Object> search(int in, int out, int guests, int typeId, boolean accessibleOnly) {
        validateStay(in, out, guests);
        List<RoomType> types = new ArrayList<>(repo.state().getRoomTypes());
        Collections.sort(types, new Comparator<RoomType>() {
            @Override
            public int compare(RoomType a, RoomType b) {
                return Long.compare(a.getBasePrice(), b.getBasePrice());
            }
        });
        List<Object> results = new ArrayList<>();
        for (RoomType t : types) {
            if ((typeId != 0 && t.getId() != typeId) || t.getCapacity() < guests
                    || RoomCalendar.activeRooms(repo, t.getId()) == 0) {
                continue;
            }
            List<Room> free = RoomCalendar.freeRooms(repo, t.getId(), in, out, 0);
            if (accessibleOnly) {
                free = onlyAccessible(free);
            }
            Room pick = free.isEmpty() ? null : chooseRoom(free, in, out, 0);
            Quote q = pricing.quote(t, pick, in, out, clock.today(), 0);
            results.add(Json.obj("type", t.toMap(), "available", free.size(), "quote", q.toMap(),
                    "waitlistable", free.isEmpty()));
        }
        return results;
    }

    private static List<Room> onlyAccessible(List<Room> rooms) {
        List<Room> out = new ArrayList<>();
        for (Room r : rooms) {
            if (r.isAccessible()) {
                out.add(r);
            }
        }
        return out;
    }

    /** Quote for the room that would be assigned. Throws when nothing is free. */
    public Map<String, Object> quoteFor(int typeId, int in, int out, int guests) {
        validateStay(in, out, guests);
        RoomType t = requireType(typeId, guests);
        List<Room> free = RoomCalendar.freeRooms(repo, typeId, in, out, 0);
        Room pick = free.isEmpty() ? null : chooseRoom(free, in, out, 0);
        Quote q = pricing.quote(t, pick, in, out, clock.today(), 0);
        return Json.obj("available", free.size(), "quote", q.toMap());
    }

    // ---------------------------------------------------------------- booking

    public Booking book(int guestId, int typeId, int roomPref, int in, int out, int guests, String source,
            String note) {
        validateStay(in, out, guests);
        User guest = repo.user(guestId);
        if (guest == null || guest.getRole() != Role.GUEST) {
            throw new ApiException("NOT_FOUND", "Guest not found");
        }
        RoomType type = requireType(typeId, guests);
        List<Room> free = RoomCalendar.freeRooms(repo, typeId, in, out, 0);
        Room room;
        if (roomPref > 0) {
            room = repo.room(roomPref);
            if (room == null || room.getTypeId() != typeId || !free.contains(room)) {
                throw new ApiException("NO_AVAILABILITY", "That room is not available for these dates");
            }
        } else {
            if (free.isEmpty()) {
                throw new ApiException("NO_AVAILABILITY",
                        "No " + type.getName() + " rooms are available for these dates");
            }
            room = chooseRoom(free, in, out, 0);
        }
        Quote q = pricing.quote(type, room, in, out, clock.today(), 0);
        Booking b = new Booking(repo.nextId(), newCode(), guestId, room.getId(), typeId, in, out, guests, source,
                note == null ? "" : note, clock.now());
        b.reprice(in, out, q.getLines(), q.getTotal(), q.isGapDeal());
        repo.state().getBookings().add(b);

        String when = DateUtil.format(in) + " to " + DateUtil.format(out);
        if (!"WAITLIST".equals(source)) {
            notifications.toUser(guestId, "success", "Booking confirmed",
                    b.getCode() + ": " + type.getName() + ", " + when);
        }
        notifications.toStaff("info", "New booking " + b.getCode(),
                guest.getName() + " booked " + type.getName() + " (room " + room.getNumber() + "), " + when
                        + (q.isGapDeal() ? " - gap-night deal" : ""));
        return b;
    }

    /**
     * Best-fit assignment: prefer a room where the stay exactly fills a gap deal, then the room
     * whose neighbouring bookings leave the smallest empty space on either side. This keeps long
     * free blocks intact for longer stays and avoids creating orphan nights.
     */
    Room chooseRoom(List<Room> candidates, int in, int out, int ignoreBookingId) {
        Room best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Room r : candidates) {
            int score = pricing.isGapDeal(r, in, out, ignoreBookingId) ? -1 : adjacency(r, in, out, ignoreBookingId);
            if (best == null || score < bestScore
                    || (score == bestScore && r.getNumber().compareTo(best.getNumber()) < 0)) {
                best = r;
                bestScore = score;
            }
        }
        return best;
    }

    private int adjacency(Room room, int in, int out, int ignoreBookingId) {
        int prevEnd = Integer.MIN_VALUE;
        int nextStart = Integer.MAX_VALUE;
        for (Booking b : repo.state().getBookings()) {
            if (b.getRoomId() != room.getId() || !b.blocksInventory() || b.getId() == ignoreBookingId) {
                continue;
            }
            if (b.effectiveCheckOut() <= in) {
                prevEnd = Math.max(prevEnd, b.effectiveCheckOut());
            }
            if (b.getCheckIn() >= out) {
                nextStart = Math.min(nextStart, b.getCheckIn());
            }
        }
        int left = prevEnd == Integer.MIN_VALUE ? 30 : Math.min(30, in - prevEnd);
        int right = nextStart == Integer.MAX_VALUE ? 30 : Math.min(30, nextStart - out);
        return left + right;
    }

    private String newCode() {
        while (true) {
            StringBuilder sb = new StringBuilder("HB-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_ALPHABET.charAt((int) (Math.random() * CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            boolean clash = false;
            for (Booking b : repo.state().getBookings()) {
                if (b.getCode().equals(code)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return code;
            }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    public Booking find(int id) {
        Booking b = repo.booking(id);
        if (b == null) {
            throw new ApiException("NOT_FOUND", "Booking not found");
        }
        return b;
    }

    private void requireOwnerOrStaff(Booking b, User actor) {
        if (!actor.getRole().isStaff() && b.getGuestId() != actor.getId()) {
            throw new ApiException("FORBIDDEN", "This booking belongs to another guest");
        }
    }

    public int refundPercent(Booking b) {
        Settings s = repo.state().getSettings();
        int daysBefore = b.getCheckIn() - clock.today();
        if (daysBefore >= s.getRefundFullDays()) {
            return 100;
        }
        if (daysBefore >= s.getRefundHalfDays()) {
            return 50;
        }
        return 0;
    }

    public Booking cancel(int id, User actor) {
        Booking b = find(id);
        requireOwnerOrStaff(b, actor);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException("STATE", "Only upcoming bookings can be cancelled");
        }
        int pct = refundPercent(b);
        long refund = Money.percent(b.getTotal(), pct);
        b.setRefund(refund);
        b.setStatus(BookingStatus.CANCELLED);
        User guest = repo.user(b.getGuestId());
        String name = guest == null ? "Guest" : guest.getName();
        notifications.toUser(b.getGuestId(), "warning", "Booking cancelled",
                b.getCode() + " was cancelled. Refund: " + pct + "% of the booking total.");
        notifications.toStaff("warning", "Booking cancelled " + b.getCode(),
                name + " - " + DateUtil.format(b.getCheckIn()) + " to " + DateUtil.format(b.getCheckOut())
                        + ", refund " + pct + "%");
        onInventoryFreed.run();
        return b;
    }

    public Booking modify(int id, int in, int out, User actor) {
        Booking b = find(id);
        requireOwnerOrStaff(b, actor);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException("STATE", "Only upcoming bookings can be changed");
        }
        validateStay(in, out, b.getGuests());
        RoomType type = requireType(b.getTypeId(), b.getGuests());
        Room room = repo.room(b.getRoomId());
        if (room == null || !RoomCalendar.roomFree(repo, room, in, out, b.getId())) {
            List<Room> free = RoomCalendar.freeRooms(repo, b.getTypeId(), in, out, b.getId());
            if (free.isEmpty()) {
                throw new ApiException("NO_AVAILABILITY", "No " + type.getName() + " room is free for the new dates");
            }
            room = chooseRoom(free, in, out, b.getId());
        }
        Quote q = pricing.quote(type, room, in, out, clock.today(), b.getId());
        long before = b.getTotal();
        b.setRoomId(room.getId());
        b.reprice(in, out, q.getLines(), q.getTotal(), q.isGapDeal());
        long diff = q.getTotal() - before;
        notifications.toUser(b.getGuestId(), "info", "Booking updated", b.getCode() + " now runs "
                + DateUtil.format(in) + " to " + DateUtil.format(out) + ". New total changes by "
                + (diff >= 0 ? "+" : "") + Money.plain(diff));
        notifications.toStaff("info", "Booking changed " + b.getCode(),
                "Now " + DateUtil.format(in) + " to " + DateUtil.format(out) + ", room " + room.getNumber());
        onInventoryFreed.run();
        return b;
    }

    public Booking checkIn(int id) {
        Booking b = find(id);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException("STATE", "Only confirmed bookings can be checked in");
        }
        int today = clock.today();
        if (today < b.getCheckIn()) {
            throw new ApiException("STATE", "Check-in opens on " + DateUtil.format(b.getCheckIn()));
        }
        if (today >= b.getCheckOut()) {
            throw new ApiException("STATE", "This stay has already ended");
        }
        Room room = repo.room(b.getRoomId());
        if (room == null || room.getStatus() != RoomStatus.ACTIVE) {
            throw new ApiException("STATE", "The assigned room is under maintenance");
        }
        b.setStatus(BookingStatus.CHECKED_IN);
        notifications.toUser(b.getGuestId(), "success", "Welcome!",
                "You are checked in to room " + room.getNumber() + ". Enjoy your stay.");
        return b;
    }

    public Booking checkOut(int id) {
        Booking b = find(id);
        if (b.getStatus() != BookingStatus.CHECKED_IN) {
            throw new ApiException("STATE", "Only checked-in guests can be checked out");
        }
        b.setStatus(BookingStatus.CHECKED_OUT);
        b.setActualCheckOut(clock.today());
        notifications.toUser(b.getGuestId(), "info", "Thank you for staying",
                "Your invoice for " + b.getCode() + " is ready.");
        onInventoryFreed.run();
        return b;
    }

    public Booking addExtra(int id, String description, long amount) {
        Booking b = find(id);
        if (b.getStatus() != BookingStatus.CHECKED_IN && b.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException("STATE", "Extras can only be added to active bookings");
        }
        if (description == null || description.isEmpty() || amount <= 0) {
            throw new ApiException("VALIDATION", "Extras need a description and a positive amount");
        }
        b.getExtras().add(new PriceLine(description, amount, "extra"));
        return b;
    }

    // ---------------------------------------------------------------- gap deals

    /** Short free windows between two bookings of the same room, offered at a discount. */
    public List<Object> gapDeals() {
        Settings s = repo.state().getSettings();
        List<Object> deals = new ArrayList<>();
        if (s.getGapDiscountPercent() <= 0) {
            return deals;
        }
        Set<String> seen = new HashSet<>();
        for (Room room : repo.state().getRooms()) {
            if (room.getStatus() != RoomStatus.ACTIVE) {
                continue;
            }
            List<Booking> list = new ArrayList<>();
            for (Booking b : repo.state().getBookings()) {
                if (b.getRoomId() == room.getId() && b.blocksInventory()) {
                    list.add(b);
                }
            }
            Collections.sort(list, new Comparator<Booking>() {
                @Override
                public int compare(Booking a, Booking b) {
                    return Integer.compare(a.getCheckIn(), b.getCheckIn());
                }
            });
            for (int i = 0; i + 1 < list.size(); i++) {
                int start = list.get(i).effectiveCheckOut();
                int end = list.get(i + 1).getCheckIn();
                int len = end - start;
                if (len < 1 || len > s.getGapMaxNights() || start < clock.today()) {
                    continue;
                }
                String key = room.getTypeId() + ":" + start + ":" + end;
                if (!seen.add(key)) {
                    continue;
                }
                RoomType t = repo.type(room.getTypeId());
                Quote q = pricing.quote(t, room, start, end, clock.today(), 0);
                if (!q.isGapDeal()) {
                    continue;
                }
                deals.add(Json.obj("type", t.toMap(), "checkIn", DateUtil.format(start),
                        "checkOut", DateUtil.format(end), "nights", len, "quote", q.toMap(),
                        "savings", q.getGapSavings(), "_sort", start));
            }
        }
        Collections.sort(deals, new Comparator<Object>() {
            @Override
            @SuppressWarnings("unchecked")
            public int compare(Object a, Object b) {
                return Long.compare(((Number) ((Map<String, Object>) a).get("_sort")).longValue(),
                        ((Number) ((Map<String, Object>) b).get("_sort")).longValue());
            }
        });
        for (Object d : deals) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) d;
            m.remove("_sort");
        }
        return deals;
    }

    // ---------------------------------------------------------------- views

    public Map<String, Object> view(Booking b) {
        Map<String, Object> m = b.toMap();
        User guest = repo.user(b.getGuestId());
        Room room = repo.room(b.getRoomId());
        RoomType type = repo.type(b.getTypeId());
        m.put("guest", guest == null ? null : Json.obj("id", guest.getId(), "name", guest.getName(),
                "email", guest.getEmail(), "phone", guest.getPhone()));
        m.put("roomNumber", room == null ? "?" : room.getNumber());
        m.put("typeName", type == null ? "?" : type.getName());
        m.put("nights", b.nights());
        m.put("extrasTotal", b.extrasTotal());
        m.put("grandTotal", b.grandTotal());
        m.put("canCancel", b.getStatus() == BookingStatus.CONFIRMED);
        m.put("refundPercentIfCancelled", b.getStatus() == BookingStatus.CONFIRMED ? refundPercent(b) : 0);
        return m;
    }

    public Map<String, Object> invoice(int id, User actor) {
        Booking b = find(id);
        requireOwnerOrStaff(b, actor);
        Map<String, Object> m = view(b);
        Settings s = repo.state().getSettings();
        m.put("hotel", Json.obj("name", s.getHotelName(), "currency", s.getCurrency(),
                "checkInTime", s.toMap().get("checkInTime"), "checkOutTime", s.toMap().get("checkOutTime"),
                "taxPercent", s.getTaxPercent()));
        m.put("issuedOn", DateUtil.format(clock.today()));
        return m;
    }
}

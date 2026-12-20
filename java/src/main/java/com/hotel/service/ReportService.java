package com.hotel.service;

import com.hotel.model.Booking;
import com.hotel.model.BookingStatus;
import com.hotel.model.Room;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.model.WaitStatus;
import com.hotel.model.WaitlistEntry;
import com.hotel.repo.Repository;
import com.hotel.util.Clock;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;
import com.hotel.util.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Dashboard numbers, the room-timeline calendar and CSV export. */
public class ReportService {
    private final Repository repo;
    private final Clock clock;
    private final BookingService bookings;

    public ReportService(Repository repo, Clock clock, BookingService bookings) {
        this.repo = repo;
        this.clock = clock;
        this.bookings = bookings;
    }

    private static long revenueOf(Booking b) {
        if (b.getStatus() == BookingStatus.CANCELLED) {
            return b.getTotal() - b.getRefund();
        }
        return b.grandTotal();
    }

    public Map<String, Object> dashboard() {
        int today = clock.today();
        int active = RoomCalendar.activeRooms(repo, 0);
        int occupiedToday = RoomCalendar.bookedCount(repo, 0, today, 0);
        int arrivals = 0;
        int departures = 0;
        int inHouse = 0;
        long booked = 0;
        long realized = 0;
        long roomNights = 0;
        int[] counts = new int[BookingStatus.values().length];
        for (Booking b : repo.state().getBookings()) {
            counts[b.getStatus().ordinal()]++;
            booked += revenueOf(b);
            if (b.getStatus() == BookingStatus.CHECKED_OUT) {
                realized += b.grandTotal();
            }
            if (b.getStatus() != BookingStatus.CANCELLED) {
                roomNights += b.nights();
            }
            if (b.getStatus() == BookingStatus.CONFIRMED && b.getCheckIn() == today) {
                arrivals++;
            }
            if (b.getStatus() == BookingStatus.CHECKED_IN) {
                inHouse++;
                if (b.getCheckOut() == today) {
                    departures++;
                }
            }
        }
        List<Object> series = new ArrayList<>();
        for (int d = today - 7; d <= today + 14; d++) {
            int n = RoomCalendar.bookedCount(repo, 0, d, 0);
            series.add(Json.obj("date", DateUtil.format(d), "booked", n,
                    "percent", active == 0 ? 0 : Math.min(100, n * 100 / active), "today", d == today));
        }
        List<Object> byType = new ArrayList<>();
        for (RoomType t : repo.state().getRoomTypes()) {
            long rev = 0;
            int count = 0;
            for (Booking b : repo.state().getBookings()) {
                if (b.getTypeId() == t.getId()) {
                    rev += revenueOf(b);
                    if (b.getStatus() != BookingStatus.CANCELLED) {
                        count++;
                    }
                }
            }
            byType.add(Json.obj("name", t.getName(), "revenue", rev, "bookings", count));
        }
        Map<String, Object> statusCounts = Json.obj();
        for (BookingStatus st : BookingStatus.values()) {
            statusCounts.put(st.name(), counts[st.ordinal()]);
        }
        int waiting = 0;
        for (WaitlistEntry w : repo.state().getWaitlist()) {
            if (w.getStatus() == WaitStatus.WAITING) {
                waiting++;
            }
        }
        return Json.obj("rooms", repo.state().getRooms().size(), "activeRooms", active,
                "occupiedToday", occupiedToday,
                "occupancyPercent", active == 0 ? 0 : Math.min(100, occupiedToday * 100 / active),
                "arrivalsToday", arrivals, "departuresToday", departures, "inHouse", inHouse,
                "revenueBooked", booked, "revenueRealized", realized,
                "averageNightlyRate", roomNights == 0 ? 0 : booked / roomNights,
                "occupancySeries", series, "revenueByType", byType, "statusCounts", statusCounts,
                "waitlistWaiting", waiting, "gapDeals", bookings.gapDeals().size(),
                "totalBookings", repo.state().getBookings().size());
    }

    public Map<String, Object> calendar(int start, int days) {
        int end = start + days;
        List<Object> rooms = new ArrayList<>();
        for (Room r : repo.state().getRooms()) {
            RoomType t = repo.type(r.getTypeId());
            List<Object> items = new ArrayList<>();
            for (Booking b : repo.state().getBookings()) {
                if (b.getRoomId() == r.getId() && b.blocksInventory()
                        && RoomCalendar.overlap(start, end, b.getCheckIn(), b.effectiveCheckOut())) {
                    User g = repo.user(b.getGuestId());
                    items.add(Json.obj("id", b.getId(), "code", b.getCode(), "guest", g == null ? "?" : g.getName(),
                            "checkIn", DateUtil.format(b.getCheckIn()),
                            "checkOut", DateUtil.format(b.effectiveCheckOut()), "status", b.getStatus().name(),
                            "gapDeal", b.isGapDeal()));
                }
            }
            rooms.add(Json.obj("id", r.getId(), "number", r.getNumber(), "typeName", t == null ? "?" : t.getName(),
                    "status", r.getStatus().name(), "bookings", items));
        }
        return Json.obj("start", DateUtil.format(start), "days", days, "today", DateUtil.format(clock.today()),
                "rooms", rooms);
    }

    public String csv() {
        StringBuilder sb = new StringBuilder();
        sb.append("Code,Guest,Email,Room,Type,Check-in,Check-out,Nights,Status,Total,Extras,Refund,Source\n");
        for (Booking b : repo.state().getBookings()) {
            User g = repo.user(b.getGuestId());
            Room r = repo.room(b.getRoomId());
            RoomType t = repo.type(b.getTypeId());
            sb.append(cell(b.getCode())).append(',').append(cell(g == null ? "" : g.getName())).append(',')
                    .append(cell(g == null ? "" : g.getEmail())).append(',').append(cell(r == null ? "" : r.getNumber()))
                    .append(',').append(cell(t == null ? "" : t.getName())).append(',')
                    .append(DateUtil.format(b.getCheckIn())).append(',').append(DateUtil.format(b.getCheckOut()))
                    .append(',').append(b.nights()).append(',').append(b.getStatus().name()).append(',')
                    .append(Money.plain(b.getTotal())).append(',').append(Money.plain(b.extrasTotal())).append(',')
                    .append(Money.plain(b.getRefund())).append(',').append(cell(b.getSource())).append('\n');
        }
        return sb.toString();
    }

    private static String cell(String v) {
        String s = v == null ? "" : v;
        // Neutralise spreadsheet formulas, then quote.
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}

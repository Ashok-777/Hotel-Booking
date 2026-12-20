package com.hotel;

import com.hotel.model.Booking;
import com.hotel.model.BookingStatus;
import com.hotel.model.Role;
import com.hotel.model.Room;
import com.hotel.model.RoomStatus;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.model.WaitStatus;
import com.hotel.model.WaitlistEntry;
import com.hotel.model.Notification;
import com.hotel.util.ApiException;
import com.hotel.util.Args;
import com.hotel.util.Clock;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The single entry point the browser talks to: {@code call(method, jsonArgs)} returns a JSON
 * envelope {@code {ok, data, dirty}} or {@code {ok:false, code, error}}. There is no server and
 * no network: this class runs in the page, compiled from Java to JavaScript.
 *
 * Special argument keys added by the page: {@code _today} (visitor's local date) and
 * {@code _uid} (signed-in user of this tab).
 */
public final class Api {
    private enum Access { PUBLIC, USER, STAFF, ADMIN }

    private static final Map<String, Access> ACCESS = new HashMap<>();
    private static final Set<String> MUTATING = new HashSet<>();

    private static void rule(Access access, boolean mutating, String... methods) {
        for (String m : methods) {
            ACCESS.put(m, access);
            if (mutating) {
                MUTATING.add(m);
            }
        }
    }

    static {
        rule(Access.PUBLIC, false, "status", "load", "dump", "login");
        rule(Access.PUBLIC, true, "setup", "register");
        rule(Access.USER, false, "me", "getSettings", "listTypes", "search", "quote", "myBookings", "myWaitlist",
                "gapDeals", "notifications", "invoice");
        rule(Access.USER, true, "book", "cancel", "modify", "joinWaitlist", "cancelWaitlist", "markRead");
        rule(Access.STAFF, false, "allBookings", "allWaitlist", "listRooms", "listGuests", "dashboard", "calendar",
                "exportCsv");
        rule(Access.STAFF, true, "checkIn", "checkOut", "addExtra", "createGuest", "setRoomStatus");
        rule(Access.ADMIN, false, "listStaff");
        rule(Access.ADMIN, true, "saveType", "deleteType", "saveRoom", "deleteRoom", "updateSettings", "createStaff",
                "resetAll");
    }

    private final Hotel hotel;

    public Api() {
        this(new Hotel(new Clock()));
    }

    public Api(Hotel hotel) {
        this.hotel = hotel;
    }

    public Hotel hotel() {
        return hotel;
    }

    public String call(String method, String argsJson) {
        try {
            final Args a = Args.parse(argsJson);
            if (a.has("_today")) {
                hotel.clock.setToday(a.str("_today", ""));
            } else {
                hotel.clock.setTodayEpoch((int) (System.currentTimeMillis() / 86400000L));
            }
            Access access = ACCESS.get(method);
            if (access == null) {
                throw new ApiException("NOT_FOUND", "Unknown method: " + method);
            }
            final User user = a.has("_uid") ? hotel.repo.user(a.reqInt("_uid")) : null;
            enforce(access, user);
            final String m = method;
            boolean mutating = MUTATING.contains(method);
            Object data;
            if (mutating) {
                data = hotel.repo.inTransaction(new java.util.function.Supplier<Object>() {
                    @Override
                    public Object get() {
                        return dispatch(m, a, user);
                    }
                });
            } else {
                data = dispatch(m, a, user);
            }
            return Json.stringify(Json.obj("ok", true, "data", data, "dirty", mutating));
        } catch (ApiException e) {
            return error(e.getCode(), e.getMessage());
        } catch (RuntimeException e) {
            return error("INTERNAL", "Unexpected error: " + e.getMessage());
        }
    }

    private static String error(String code, String message) {
        return Json.stringify(Json.obj("ok", false, "code", code, "error", message));
    }

    private static void enforce(Access access, User user) {
        if (access == Access.PUBLIC) {
            return;
        }
        if (user == null) {
            throw new ApiException("AUTH", "Please sign in");
        }
        if (access == Access.STAFF && !user.getRole().isStaff()) {
            throw new ApiException("FORBIDDEN", "Staff only");
        }
        if (access == Access.ADMIN && user.getRole() != Role.ADMIN) {
            throw new ApiException("FORBIDDEN", "Admin only");
        }
    }

    // ------------------------------------------------------------------ dispatch

    private Object dispatch(String method, Args a, User user) {
        switch (method) {
            case "status":
                return Json.obj("setupDone", hotel.auth.isSetupDone(),
                        "hotelName", hotel.repo.state().getSettings().getHotelName(),
                        "currency", hotel.repo.state().getSettings().getCurrency());
            case "load":
                hotel.repo.load(a.req("state"));
                return Json.obj("setupDone", hotel.auth.isSetupDone());
            case "dump":
                return hotel.repo.dump();
            case "setup":
                return Json.obj("user", hotel.auth.setup(a).publicMap());
            case "login":
                return Json.obj("user", hotel.auth.login(a.str("email", ""), a.str("password", "")).publicMap());
            case "register":
                return Json.obj("user", hotel.auth.register(a.req("name"), a.str("email", ""), a.str("phone", ""),
                        a.str("password", "")).publicMap());
            case "me":
                return user.publicMap();
            case "getSettings":
                return hotel.repo.state().getSettings().toMap();
            case "updateSettings":
                hotel.repo.state().getSettings().update(a);
                return hotel.repo.state().getSettings().toMap();
            case "listTypes":
                return listTypes();
            case "saveType":
                return hotel.catalog.saveType(a).toMap();
            case "deleteType":
                hotel.catalog.deleteType(a.reqInt("id"));
                return Json.obj();
            case "listRooms":
                return listRooms();
            case "saveRoom":
                return hotel.catalog.saveRoom(a).toMap();
            case "deleteRoom":
                hotel.catalog.deleteRoom(a.reqInt("id"));
                return Json.obj();
            case "setRoomStatus":
                return hotel.catalog.setStatus(a.reqInt("id"), parseRoomStatus(a.req("status"))).toMap();
            case "search":
                return hotel.bookings.search(DateUtil.parse(a.req("checkIn")), DateUtil.parse(a.req("checkOut")),
                        a.integer("guests", 1), a.integer("typeId", 0), a.bool("accessible", false));
            case "quote":
                return hotel.bookings.quoteFor(a.reqInt("typeId"), DateUtil.parse(a.req("checkIn")),
                        DateUtil.parse(a.req("checkOut")), a.integer("guests", 1));
            case "gapDeals":
                return hotel.bookings.gapDeals();
            case "book":
                return book(a, user);
            case "myBookings":
                return viewBookings(user.getId(), null);
            case "allBookings":
                return viewBookings(0, a.str("status", null));
            case "cancel":
                return hotel.bookings.view(hotel.bookings.cancel(a.reqInt("id"), user));
            case "modify":
                return hotel.bookings.view(hotel.bookings.modify(a.reqInt("id"), DateUtil.parse(a.req("checkIn")),
                        DateUtil.parse(a.req("checkOut")), user));
            case "checkIn":
                return hotel.bookings.view(hotel.bookings.checkIn(a.reqInt("id")));
            case "checkOut":
                return hotel.bookings.view(hotel.bookings.checkOut(a.reqInt("id")));
            case "addExtra":
                return hotel.bookings.view(hotel.bookings.addExtra(a.reqInt("id"), a.str("description", ""),
                        a.lng("amount", 0)));
            case "invoice":
                return hotel.bookings.invoice(a.reqInt("id"), user);
            case "joinWaitlist":
                return joinWaitlist(a, user);
            case "cancelWaitlist":
                return waitView(hotel.waitlist.cancel(a.reqInt("id"), user));
            case "myWaitlist":
                return waitViews(user.getId());
            case "allWaitlist":
                return waitViews(0);
            case "notifications":
                return notifications(user);
            case "markRead":
                hotel.notifications.markAllRead(user);
                return Json.obj();
            case "listGuests":
                return listGuests();
            case "createGuest":
                return hotel.auth.createWalkIn(a.req("name"), a.str("email", ""), a.str("phone", "")).publicMap();
            case "listStaff":
                return listStaff();
            case "createStaff":
                return hotel.auth.createStaff(a.req("name"), a.str("email", ""), a.str("password", "")).publicMap();
            case "dashboard":
                return hotel.reports.dashboard();
            case "calendar":
                return hotel.reports.calendar(DateUtil.parse(a.req("start")), a.integer("days", 14));
            case "exportCsv":
                return hotel.reports.csv();
            case "resetAll":
                hotel.repo.reset();
                return Json.obj();
            default:
                throw new ApiException("NOT_FOUND", "Unknown method: " + method);
        }
    }

    private static RoomStatus parseRoomStatus(String s) {
        try {
            return RoomStatus.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new ApiException("VALIDATION", "Unknown room status");
        }
    }

    // ------------------------------------------------------------------ handlers

    private Object book(Args a, User user) {
        int guestId;
        int roomPref = 0;
        String source = "GUEST";
        if (user.getRole().isStaff()) {
            source = "STAFF";
            roomPref = a.integer("roomId", 0);
            if (a.has("guestId")) {
                guestId = a.reqInt("guestId");
            } else {
                guestId = hotel.auth.createWalkIn(a.req("guestName"), a.str("guestEmail", ""),
                        a.str("guestPhone", "")).getId();
            }
        } else {
            guestId = user.getId();
        }
        Booking b = hotel.bookings.book(guestId, a.reqInt("typeId"), roomPref, DateUtil.parse(a.req("checkIn")),
                DateUtil.parse(a.req("checkOut")), a.integer("guests", 1), source, a.str("note", ""));
        return hotel.bookings.view(b);
    }

    private Object joinWaitlist(Args a, User user) {
        int guestId = user.getRole().isStaff() ? a.reqInt("guestId") : user.getId();
        return waitView(hotel.waitlist.join(guestId, a.reqInt("typeId"), DateUtil.parse(a.req("checkIn")),
                DateUtil.parse(a.req("checkOut")), a.integer("guests", 1)));
    }

    private List<Object> listTypes() {
        List<Object> out = new ArrayList<>();
        for (RoomType t : hotel.repo.state().getRoomTypes()) {
            Map<String, Object> m = t.toMap();
            int count = 0;
            for (Room r : hotel.repo.state().getRooms()) {
                if (r.getTypeId() == t.getId()) {
                    count++;
                }
            }
            m.put("roomCount", count);
            out.add(m);
        }
        return out;
    }

    private List<Object> listRooms() {
        List<Object> out = new ArrayList<>();
        List<Room> rooms = new ArrayList<>(hotel.repo.state().getRooms());
        Collections.sort(rooms, new Comparator<Room>() {
            @Override
            public int compare(Room x, Room y) {
                return x.getNumber().compareTo(y.getNumber());
            }
        });
        for (Room r : rooms) {
            Map<String, Object> m = r.toMap();
            RoomType t = hotel.repo.type(r.getTypeId());
            m.put("typeName", t == null ? "?" : t.getName());
            out.add(m);
        }
        return out;
    }

    private List<Object> viewBookings(int guestId, String status) {
        List<Booking> list = new ArrayList<>();
        for (Booking b : hotel.repo.state().getBookings()) {
            if ((guestId == 0 || b.getGuestId() == guestId)
                    && (status == null || status.isEmpty() || b.getStatus().name().equals(status))) {
                list.add(b);
            }
        }
        Collections.sort(list, new Comparator<Booking>() {
            @Override
            public int compare(Booking x, Booking y) {
                int c = Integer.compare(y.getCheckIn(), x.getCheckIn());
                return c != 0 ? c : Integer.compare(y.getId(), x.getId());
            }
        });
        List<Object> out = new ArrayList<>();
        for (Booking b : list) {
            out.add(hotel.bookings.view(b));
        }
        return out;
    }

    private Map<String, Object> waitView(WaitlistEntry w) {
        Map<String, Object> m = w.toMap();
        User g = hotel.repo.user(w.getGuestId());
        RoomType t = hotel.repo.type(w.getTypeId());
        m.put("guestName", g == null ? "?" : g.getName());
        m.put("typeName", t == null ? "?" : t.getName());
        return m;
    }

    private List<Object> waitViews(int guestId) {
        List<Object> out = new ArrayList<>();
        List<WaitlistEntry> all = hotel.repo.state().getWaitlist();
        for (int i = all.size() - 1; i >= 0; i--) {
            WaitlistEntry w = all.get(i);
            if (guestId == 0 || w.getGuestId() == guestId) {
                out.add(waitView(w));
            }
        }
        return out;
    }

    private Object notifications(User user) {
        List<Object> items = new ArrayList<>();
        int unread = 0;
        for (Notification n : hotel.notifications.forUser(user, 40)) {
            items.add(n.toMap());
            if (!n.isRead()) {
                unread++;
            }
        }
        return Json.obj("items", items, "unread", unread);
    }

    private List<Object> listGuests() {
        List<Object> out = new ArrayList<>();
        for (User u : hotel.repo.state().getUsers()) {
            if (u.getRole() != Role.GUEST) {
                continue;
            }
            int stays = 0;
            for (Booking b : hotel.repo.state().getBookings()) {
                if (b.getGuestId() == u.getId() && b.getStatus() != BookingStatus.CANCELLED) {
                    stays++;
                }
            }
            Map<String, Object> m = u.publicMap();
            m.put("bookings", stays);
            out.add(m);
        }
        return out;
    }

    private List<Object> listStaff() {
        List<Object> out = new ArrayList<>();
        for (User u : hotel.repo.state().getUsers()) {
            if (u.getRole().isStaff()) {
                out.add(u.publicMap());
            }
        }
        return out;
    }

    /** Referenced so unused-import tools stay quiet; WaitStatus is part of the public data model. */
    static boolean isWaiting(WaitlistEntry w) {
        return w.getStatus() == WaitStatus.WAITING;
    }
}

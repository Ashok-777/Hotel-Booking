package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Everything the app stores. Serialised to one JSON document that the browser keeps in localStorage. */
public final class HotelState {
    private Settings settings = new Settings();
    private final List<RoomType> roomTypes = new ArrayList<>();
    private final List<Room> rooms = new ArrayList<>();
    private final List<User> users = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();
    private final List<WaitlistEntry> waitlist = new ArrayList<>();
    private final List<Notification> notifications = new ArrayList<>();
    private int nextId = 1;

    public Settings getSettings() {
        return settings;
    }

    public List<RoomType> getRoomTypes() {
        return roomTypes;
    }

    public List<Room> getRooms() {
        return rooms;
    }

    public List<User> getUsers() {
        return users;
    }

    public List<Booking> getBookings() {
        return bookings;
    }

    public List<WaitlistEntry> getWaitlist() {
        return waitlist;
    }

    public List<Notification> getNotifications() {
        return notifications;
    }

    public int takeId() {
        return nextId++;
    }

    public Map<String, Object> toMap() {
        List<Object> t = new ArrayList<>();
        for (RoomType x : roomTypes) {
            t.add(x.toMap());
        }
        List<Object> r = new ArrayList<>();
        for (Room x : rooms) {
            r.add(x.toMap());
        }
        List<Object> u = new ArrayList<>();
        for (User x : users) {
            u.add(x.toMap());
        }
        List<Object> b = new ArrayList<>();
        for (Booking x : bookings) {
            b.add(x.toMap());
        }
        List<Object> w = new ArrayList<>();
        for (WaitlistEntry x : waitlist) {
            w.add(x.toMap());
        }
        List<Object> n = new ArrayList<>();
        for (Notification x : notifications) {
            n.add(x.toMap());
        }
        return Json.obj("version", 1, "nextId", nextId, "settings", settings.toMap(), "roomTypes", t, "rooms", r,
                "users", u, "bookings", b, "waitlist", w, "notifications", n);
    }

    public static HotelState fromArgs(Args a) {
        HotelState s = new HotelState();
        s.nextId = a.integer("nextId", 1);
        s.settings = Settings.fromArgs(new Args(null));
        if (a.has("settings")) {
            s.settings = Settings.fromArgs(new Args(castMap(a.raw().get("settings"))));
        }
        for (Args x : a.objects("roomTypes")) {
            s.roomTypes.add(RoomType.fromArgs(x));
        }
        for (Args x : a.objects("rooms")) {
            s.rooms.add(Room.fromArgs(x));
        }
        for (Args x : a.objects("users")) {
            s.users.add(User.fromArgs(x));
        }
        for (Args x : a.objects("bookings")) {
            s.bookings.add(Booking.fromArgs(x));
        }
        for (Args x : a.objects("waitlist")) {
            s.waitlist.add(WaitlistEntry.fromArgs(x));
        }
        for (Args x : a.objects("notifications")) {
            s.notifications.add(Notification.fromArgs(x));
        }
        return s;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return (Map<String, Object>) o;
    }
}

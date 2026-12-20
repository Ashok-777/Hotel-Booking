package com.hotel;

import com.hotel.model.Booking;
import com.hotel.model.Room;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.util.Args;
import com.hotel.util.Clock;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;

/** Builds a small hotel for tests. "Today" is Monday 2027-03-01. */
final class Fixture {
    static final int TODAY = DateUtil.parse("2027-03-01");

    final Clock clock = new Clock();
    final Hotel hotel;
    final User admin;

    Fixture() {
        clock.setTodayEpoch(TODAY);
        hotel = new Hotel(clock);
        admin = hotel.auth.setup(args("hotelName", "Test Hotel", "name", "Admin", "email", "admin@test.com",
                "password", "secret1"));
    }

    static Args args(Object... kv) {
        return new Args(Json.obj(kv));
    }

    static int d(String iso) {
        return DateUtil.parse(iso);
    }

    RoomType type(String name, long price, int capacity) {
        return hotel.catalog.saveType(args("name", name, "basePrice", price, "capacity", capacity));
    }

    Room room(String number, RoomType type) {
        return hotel.catalog.saveRoom(args("number", number, "typeId", type.getId()));
    }

    User guest(String name) {
        return hotel.auth.register(name, name.toLowerCase() + "@test.com", "", "secret1");
    }

    Booking book(User guest, RoomType type, String in, String out) {
        return hotel.bookings.book(guest.getId(), type.getId(), 0, d(in), d(out), 1, "GUEST", "");
    }
}

package com.hotel.repo;

import com.hotel.model.Booking;
import com.hotel.model.HotelState;
import com.hotel.model.Room;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.function.Supplier;

/**
 * Holds the hotel state and provides lookups plus an all-or-nothing
 * {@link #inTransaction(Supplier)}: if the work throws, the state is rolled back
 * to the snapshot taken before it started. Never cache state().getXxx() lists
 * across calls, because a rollback replaces the state object.
 */
public class Repository {
    private HotelState state = new HotelState();

    public HotelState state() {
        return state;
    }

    public String dump() {
        return Json.stringify(state.toMap());
    }

    public void load(String json) {
        state = HotelState.fromArgs(Args.parse(json));
    }

    public void reset() {
        state = new HotelState();
    }

    public int nextId() {
        return state.takeId();
    }

    public <T> T inTransaction(Supplier<T> work) {
        String snapshot = dump();
        try {
            return work.get();
        } catch (RuntimeException e) {
            load(snapshot);
            throw e;
        }
    }

    public RoomType type(int id) {
        for (RoomType t : state.getRoomTypes()) {
            if (t.getId() == id) {
                return t;
            }
        }
        return null;
    }

    public Room room(int id) {
        for (Room r : state.getRooms()) {
            if (r.getId() == id) {
                return r;
            }
        }
        return null;
    }

    public User user(int id) {
        for (User u : state.getUsers()) {
            if (u.getId() == id) {
                return u;
            }
        }
        return null;
    }

    public User userByEmail(String email) {
        for (User u : state.getUsers()) {
            if (u.getEmail().equalsIgnoreCase(email)) {
                return u;
            }
        }
        return null;
    }

    public Booking booking(int id) {
        for (Booking b : state.getBookings()) {
            if (b.getId() == id) {
                return b;
            }
        }
        return null;
    }
}

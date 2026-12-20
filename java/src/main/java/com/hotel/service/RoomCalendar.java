package com.hotel.service;

import com.hotel.model.Booking;
import com.hotel.model.Room;
import com.hotel.model.RoomStatus;
import com.hotel.repo.Repository;
import java.util.ArrayList;
import java.util.List;

/** Availability maths: which rooms are free, how busy a day is, and where orphan gaps are. */
public final class RoomCalendar {
    private RoomCalendar() {
    }

    /** Half-open ranges [aIn, aOut) and [bIn, bOut) overlap. */
    public static boolean overlap(int aIn, int aOut, int bIn, int bOut) {
        return aIn < bOut && bIn < aOut;
    }

    public static boolean roomFree(Repository repo, Room room, int in, int out, int ignoreBookingId) {
        if (room.getStatus() != RoomStatus.ACTIVE) {
            return false;
        }
        for (Booking b : repo.state().getBookings()) {
            if (b.getRoomId() == room.getId() && b.blocksInventory() && b.getId() != ignoreBookingId
                    && overlap(in, out, b.getCheckIn(), b.effectiveCheckOut())) {
                return false;
            }
        }
        return true;
    }

    /** typeId 0 means any type. */
    public static List<Room> freeRooms(Repository repo, int typeId, int in, int out, int ignoreBookingId) {
        List<Room> out2 = new ArrayList<>();
        for (Room r : repo.state().getRooms()) {
            if ((typeId == 0 || r.getTypeId() == typeId) && roomFree(repo, r, in, out, ignoreBookingId)) {
                out2.add(r);
            }
        }
        return out2;
    }

    public static int activeRooms(Repository repo, int typeId) {
        int n = 0;
        for (Room r : repo.state().getRooms()) {
            if ((typeId == 0 || r.getTypeId() == typeId) && r.getStatus() == RoomStatus.ACTIVE) {
                n++;
            }
        }
        return n;
    }

    /** Rooms of this type (0 = any) that hold a booking on the night starting on {@code day}. */
    public static int bookedCount(Repository repo, int typeId, int day, int ignoreBookingId) {
        int n = 0;
        for (Booking b : repo.state().getBookings()) {
            if (!b.blocksInventory() || b.getId() == ignoreBookingId) {
                continue;
            }
            if (typeId != 0 && b.getTypeId() != typeId) {
                continue;
            }
            if (day >= b.getCheckIn() && day < b.effectiveCheckOut()) {
                n++;
            }
        }
        return n;
    }

    /**
     * Returns {previousCheckOut, nextCheckIn} for the free window around a stay,
     * or null when the room has no booking on one of the two sides.
     */
    public static int[] gapWindow(Repository repo, Room room, int in, int out, int ignoreBookingId) {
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
        if (prevEnd == Integer.MIN_VALUE || nextStart == Integer.MAX_VALUE) {
            return null;
        }
        return new int[] {prevEnd, nextStart};
    }
}

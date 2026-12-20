package com.hotel.service;

import com.hotel.model.Booking;
import com.hotel.model.BookingStatus;
import com.hotel.model.Room;
import com.hotel.model.RoomStatus;
import com.hotel.model.RoomType;
import com.hotel.repo.Repository;
import com.hotel.util.ApiException;
import com.hotel.util.Args;
import com.hotel.util.Clock;
import java.util.List;

/** Room types and rooms (the admin's inventory). */
public class CatalogService {
    private final Repository repo;
    private final Clock clock;
    private Runnable onInventoryChanged = new Runnable() {
        @Override
        public void run() {
        }
    };

    public CatalogService(Repository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public void setOnInventoryChanged(Runnable hook) {
        this.onInventoryChanged = hook;
    }

    public RoomType saveType(Args a) {
        String name = a.req("name");
        if (name.length() > 40) {
            throw new ApiException("VALIDATION", "Room type name is too long (40 characters max)");
        }
        long price = a.reqLong("basePrice");
        if (price <= 0 || price > 100000000L) {
            throw new ApiException("VALIDATION", "Base price must be greater than zero");
        }
        int capacity = a.reqInt("capacity");
        if (capacity < 1 || capacity > 10) {
            throw new ApiException("VALIDATION", "Capacity must be between 1 and 10");
        }
        List<String> amenities = a.strings("amenities");
        if (amenities.size() > 12) {
            throw new ApiException("VALIDATION", "At most 12 amenities");
        }
        int id = a.integer("id", 0);
        for (RoomType t : repo.state().getRoomTypes()) {
            if (t.getId() != id && t.getName().equalsIgnoreCase(name)) {
                throw new ApiException("DUPLICATE", "A room type with this name already exists");
            }
        }
        if (id > 0) {
            RoomType t = repo.type(id);
            if (t == null) {
                throw new ApiException("NOT_FOUND", "Room type not found");
            }
            t.update(name, price, capacity, a.str("description", ""), amenities);
            return t;
        }
        RoomType t = new RoomType(repo.nextId(), name, price, capacity, a.str("description", ""), amenities);
        repo.state().getRoomTypes().add(t);
        return t;
    }

    public void deleteType(int id) {
        RoomType t = repo.type(id);
        if (t == null) {
            throw new ApiException("NOT_FOUND", "Room type not found");
        }
        for (Room r : repo.state().getRooms()) {
            if (r.getTypeId() == id) {
                throw new ApiException("STATE", "Remove the rooms of this type first");
            }
        }
        repo.state().getRoomTypes().remove(t);
    }

    public Room saveRoom(Args a) {
        String number = a.req("number");
        if (number.length() > 10) {
            throw new ApiException("VALIDATION", "Room number is too long (10 characters max)");
        }
        int typeId = a.reqInt("typeId");
        if (repo.type(typeId) == null) {
            throw new ApiException("NOT_FOUND", "Choose a valid room type");
        }
        int floor = a.integer("floor", 0);
        if (floor < -5 || floor > 100) {
            throw new ApiException("VALIDATION", "Floor must be between -5 and 100");
        }
        int id = a.integer("id", 0);
        for (Room r : repo.state().getRooms()) {
            if (r.getId() != id && r.getNumber().equalsIgnoreCase(number)) {
                throw new ApiException("DUPLICATE", "Room " + number + " already exists");
            }
        }
        boolean accessible = a.bool("accessible", false);
        if (id > 0) {
            Room r = repo.room(id);
            if (r == null) {
                throw new ApiException("NOT_FOUND", "Room not found");
            }
            if (r.getTypeId() != typeId && hasLiveBookings(r)) {
                throw new ApiException("STATE", "This room has upcoming bookings, so its type cannot change");
            }
            r.update(number, typeId, floor, accessible);
            onInventoryChanged.run();
            return r;
        }
        Room r = new Room(repo.nextId(), number, typeId, floor, accessible);
        repo.state().getRooms().add(r);
        onInventoryChanged.run();
        return r;
    }

    public void deleteRoom(int id) {
        Room r = repo.room(id);
        if (r == null) {
            throw new ApiException("NOT_FOUND", "Room not found");
        }
        for (Booking b : repo.state().getBookings()) {
            if (b.getRoomId() == id) {
                throw new ApiException("STATE",
                        "This room has booking history. Set it to maintenance instead of deleting it.");
            }
        }
        repo.state().getRooms().remove(r);
    }

    public Room setStatus(int id, RoomStatus status) {
        Room r = repo.room(id);
        if (r == null) {
            throw new ApiException("NOT_FOUND", "Room not found");
        }
        if (status == RoomStatus.MAINTENANCE && hasLiveBookings(r)) {
            throw new ApiException("STATE",
                    "Room " + r.getNumber() + " has current or upcoming bookings. Cancel or move them first.");
        }
        r.setStatus(status);
        if (status == RoomStatus.ACTIVE) {
            onInventoryChanged.run();
        }
        return r;
    }

    private boolean hasLiveBookings(Room r) {
        for (Booking b : repo.state().getBookings()) {
            if (b.getRoomId() == r.getId() && (b.getStatus() == BookingStatus.CONFIRMED
                    || b.getStatus() == BookingStatus.CHECKED_IN) && b.effectiveCheckOut() > clock.today()) {
                return true;
            }
        }
        return false;
    }
}

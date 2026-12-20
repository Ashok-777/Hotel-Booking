package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;
import java.util.Map;

public final class WaitlistEntry {
    private final int id;
    private final int guestId;
    private final int typeId;
    private final int checkIn;
    private final int checkOut;
    private final int guests;
    private WaitStatus status = WaitStatus.WAITING;
    private int bookingId;
    private final long createdAt;

    public WaitlistEntry(int id, int guestId, int typeId, int checkIn, int checkOut, int guests, long createdAt) {
        this.id = id;
        this.guestId = guestId;
        this.typeId = typeId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public int getGuestId() {
        return guestId;
    }

    public int getTypeId() {
        return typeId;
    }

    public int getCheckIn() {
        return checkIn;
    }

    public int getCheckOut() {
        return checkOut;
    }

    public int getGuests() {
        return guests;
    }

    public WaitStatus getStatus() {
        return status;
    }

    public int getBookingId() {
        return bookingId;
    }

    public void promote(int bookingId) {
        this.status = WaitStatus.PROMOTED;
        this.bookingId = bookingId;
    }

    public void cancel() {
        this.status = WaitStatus.CANCELLED;
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "guestId", guestId, "typeId", typeId, "checkIn", DateUtil.format(checkIn),
                "checkOut", DateUtil.format(checkOut), "guests", guests, "status", status.name(),
                "bookingId", bookingId, "createdAt", createdAt);
    }

    public static WaitlistEntry fromArgs(Args a) {
        WaitlistEntry w = new WaitlistEntry(a.reqInt("id"), a.reqInt("guestId"), a.reqInt("typeId"),
                DateUtil.parse(a.req("checkIn")), DateUtil.parse(a.req("checkOut")), a.integer("guests", 1),
                a.lng("createdAt", 0));
        w.status = WaitStatus.valueOf(a.str("status", "WAITING"));
        w.bookingId = a.integer("bookingId", 0);
        return w;
    }
}

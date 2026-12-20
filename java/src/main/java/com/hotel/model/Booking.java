package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.DateUtil;
import com.hotel.util.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Booking {
    private final int id;
    private final String code;
    private final int guestId;
    private int roomId;
    private final int typeId;
    private int checkIn;
    private int checkOut;
    private final int guests;
    private BookingStatus status = BookingStatus.CONFIRMED;
    private List<PriceLine> lines = new ArrayList<>();
    private final List<PriceLine> extras = new ArrayList<>();
    private long total;
    private boolean gapDeal;
    private long refund;
    private int actualCheckOut = -1;
    private final String source;
    private final String note;
    private final long createdAt;

    public Booking(int id, String code, int guestId, int roomId, int typeId, int checkIn, int checkOut, int guests,
            String source, String note, long createdAt) {
        this.id = id;
        this.code = code;
        this.guestId = guestId;
        this.roomId = roomId;
        this.typeId = typeId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.source = source;
        this.note = note;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public int getGuestId() {
        return guestId;
    }

    public int getRoomId() {
        return roomId;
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

    public BookingStatus getStatus() {
        return status;
    }

    public List<PriceLine> getLines() {
        return lines;
    }

    public List<PriceLine> getExtras() {
        return extras;
    }

    public long getTotal() {
        return total;
    }

    public boolean isGapDeal() {
        return gapDeal;
    }

    public long getRefund() {
        return refund;
    }

    public int getActualCheckOut() {
        return actualCheckOut;
    }

    public String getSource() {
        return source;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public int nights() {
        return checkOut - checkIn;
    }

    public long extrasTotal() {
        long sum = 0;
        for (PriceLine e : extras) {
            sum += e.getAmount();
        }
        return sum;
    }

    public long grandTotal() {
        return total + extrasTotal();
    }

    /** The last night this booking really occupies the room (early departures free the rest). */
    public int effectiveCheckOut() {
        if (status == BookingStatus.CHECKED_OUT && actualCheckOut > checkIn && actualCheckOut < checkOut) {
            return actualCheckOut;
        }
        return checkOut;
    }

    public boolean blocksInventory() {
        return status != BookingStatus.CANCELLED;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public void setRoomId(int roomId) {
        this.roomId = roomId;
    }

    public void reprice(int checkIn, int checkOut, List<PriceLine> lines, long total, boolean gapDeal) {
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.lines = lines;
        this.total = total;
        this.gapDeal = gapDeal;
    }

    public void setRefund(long refund) {
        this.refund = refund;
    }

    public void setActualCheckOut(int day) {
        this.actualCheckOut = day;
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "code", code, "guestId", guestId, "roomId", roomId, "typeId", typeId,
                "checkIn", DateUtil.format(checkIn), "checkOut", DateUtil.format(checkOut), "guests", guests,
                "status", status.name(), "lines", PriceLine.toList(lines), "extras", PriceLine.toList(extras),
                "total", total, "gapDeal", gapDeal, "refund", refund,
                "actualCheckOut", actualCheckOut < 0 ? "" : DateUtil.format(actualCheckOut),
                "source", source, "note", note, "createdAt", createdAt);
    }

    public static Booking fromArgs(Args a) {
        Booking b = new Booking(a.reqInt("id"), a.req("code"), a.reqInt("guestId"), a.reqInt("roomId"),
                a.reqInt("typeId"), DateUtil.parse(a.req("checkIn")), DateUtil.parse(a.req("checkOut")),
                a.integer("guests", 1), a.str("source", "GUEST"), a.str("note", ""), a.lng("createdAt", 0));
        b.status = BookingStatus.valueOf(a.str("status", "CONFIRMED"));
        b.lines = PriceLine.fromList(a, "lines");
        b.extras.addAll(PriceLine.fromList(a, "extras"));
        b.total = a.lng("total", 0);
        b.gapDeal = a.bool("gapDeal", false);
        b.refund = a.lng("refund", 0);
        String ac = a.str("actualCheckOut", "");
        b.actualCheckOut = ac.isEmpty() ? -1 : DateUtil.parse(ac);
        return b;
    }
}

package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.Map;

public final class Room {
    private final int id;
    private String number;
    private int typeId;
    private int floor;
    private boolean accessible;
    private RoomStatus status = RoomStatus.ACTIVE;

    public Room(int id, String number, int typeId, int floor, boolean accessible) {
        this.id = id;
        this.number = number;
        this.typeId = typeId;
        this.floor = floor;
        this.accessible = accessible;
    }

    public int getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public int getTypeId() {
        return typeId;
    }

    public int getFloor() {
        return floor;
    }

    public boolean isAccessible() {
        return accessible;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public void setStatus(RoomStatus status) {
        this.status = status;
    }

    public void update(String number, int typeId, int floor, boolean accessible) {
        this.number = number;
        this.typeId = typeId;
        this.floor = floor;
        this.accessible = accessible;
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "number", number, "typeId", typeId, "floor", floor,
                "accessible", accessible, "status", status.name());
    }

    public static Room fromArgs(Args a) {
        Room r = new Room(a.reqInt("id"), a.req("number"), a.reqInt("typeId"), a.integer("floor", 0),
                a.bool("accessible", false));
        r.status = RoomStatus.valueOf(a.str("status", "ACTIVE"));
        return r;
    }
}

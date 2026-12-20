package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class RoomType {
    private final int id;
    private String name;
    private long basePrice;
    private int capacity;
    private String description;
    private List<String> amenities = new ArrayList<>();

    public RoomType(int id, String name, long basePrice, int capacity, String description, List<String> amenities) {
        this.id = id;
        this.name = name;
        this.basePrice = basePrice;
        this.capacity = capacity;
        this.description = description;
        this.amenities = amenities;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getBasePrice() {
        return basePrice;
    }

    public int getCapacity() {
        return capacity;
    }

    public String getDescription() {
        return description;
    }

    public List<String> getAmenities() {
        return amenities;
    }

    public void update(String name, long basePrice, int capacity, String description, List<String> amenities) {
        this.name = name;
        this.basePrice = basePrice;
        this.capacity = capacity;
        this.description = description;
        this.amenities = amenities;
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "name", name, "basePrice", basePrice, "capacity", capacity,
                "description", description, "amenities", new ArrayList<Object>(amenities));
    }

    public static RoomType fromArgs(Args a) {
        return new RoomType(a.reqInt("id"), a.req("name"), a.reqLong("basePrice"), a.reqInt("capacity"),
                a.str("description", ""), a.strings("amenities"));
    }
}

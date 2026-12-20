package com.hotel.model;

public enum Role {
    ADMIN, RECEPTIONIST, GUEST;

    public boolean isStaff() {
        return this == ADMIN || this == RECEPTIONIST;
    }
}

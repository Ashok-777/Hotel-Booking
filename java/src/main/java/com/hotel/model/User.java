package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.Map;

public final class User {
    private final int id;
    private String name;
    private String email;
    private String phone;
    private Role role;
    private String salt;
    private String hash;
    private long createdAt;

    public User(int id, String name, String email, String phone, Role role, String salt, String hash, long createdAt) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.role = role;
        this.salt = salt;
        this.hash = hash;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public Role getRole() {
        return role;
    }

    public String getSalt() {
        return salt;
    }

    public String getHash() {
        return hash;
    }

    /** Walk-in guests created by staff have no password until they register. */
    public boolean canLogin() {
        return hash != null && !hash.isEmpty();
    }

    public void claim(String name, String phone, String salt, String hash) {
        this.name = name;
        if (phone != null && !phone.isEmpty()) {
            this.phone = phone;
        }
        this.salt = salt;
        this.hash = hash;
    }

    /** Full record for storage. */
    public Map<String, Object> toMap() {
        return Json.obj("id", id, "name", name, "email", email, "phone", phone, "role", role.name(),
                "salt", salt, "hash", hash, "createdAt", createdAt);
    }

    /** Safe view for the UI: never includes the password hash. */
    public Map<String, Object> publicMap() {
        return Json.obj("id", id, "name", name, "email", email, "phone", phone, "role", role.name(),
                "createdAt", createdAt, "walkIn", !canLogin());
    }

    public static User fromArgs(Args a) {
        return new User(a.reqInt("id"), a.req("name"), a.req("email"), a.str("phone", ""),
                Role.valueOf(a.req("role")), a.str("salt", ""), a.str("hash", ""), a.lng("createdAt", 0));
    }
}

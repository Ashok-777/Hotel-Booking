package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.Map;

/** audience is USER (only userId sees it) or STAFF (all staff). */
public final class Notification {
    private final int id;
    private final String audience;
    private final int userId;
    private final String type;
    private final String title;
    private final String text;
    private final long createdAt;
    private boolean read;

    public Notification(int id, String audience, int userId, String type, String title, String text, long createdAt) {
        this.id = id;
        this.audience = audience;
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.text = text;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public String getAudience() {
        return audience;
    }

    public int getUserId() {
        return userId;
    }

    public boolean isRead() {
        return read;
    }

    public void markRead() {
        this.read = true;
    }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "audience", audience, "userId", userId, "type", type, "title", title,
                "text", text, "createdAt", createdAt, "read", read);
    }

    public static Notification fromArgs(Args a) {
        Notification n = new Notification(a.reqInt("id"), a.str("audience", "USER"), a.integer("userId", 0),
                a.str("type", "info"), a.str("title", ""), a.str("text", ""), a.lng("createdAt", 0));
        n.read = a.bool("read", false);
        return n;
    }
}

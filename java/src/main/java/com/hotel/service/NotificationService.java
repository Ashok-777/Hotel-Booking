package com.hotel.service;

import com.hotel.model.Notification;
import com.hotel.model.User;
import com.hotel.repo.Repository;
import com.hotel.util.Clock;
import java.util.ArrayList;
import java.util.List;

/** In-app notifications. The browser turns new ones into toasts, sounds and system notifications. */
public class NotificationService {
    private static final int KEEP = 200;
    private final Repository repo;
    private final Clock clock;

    public NotificationService(Repository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public void toUser(int userId, String type, String title, String text) {
        add(new Notification(repo.nextId(), "USER", userId, type, title, text, clock.now()));
    }

    public void toStaff(String type, String title, String text) {
        add(new Notification(repo.nextId(), "STAFF", 0, type, title, text, clock.now()));
    }

    private void add(Notification n) {
        List<Notification> all = repo.state().getNotifications();
        all.add(n);
        while (all.size() > KEEP) {
            all.remove(0);
        }
    }

    /** Newest first, at most {@code limit}. */
    public List<Notification> forUser(User user, int limit) {
        List<Notification> out = new ArrayList<>();
        List<Notification> all = repo.state().getNotifications();
        for (int i = all.size() - 1; i >= 0 && out.size() < limit; i--) {
            Notification n = all.get(i);
            boolean mine = "USER".equals(n.getAudience()) && n.getUserId() == user.getId();
            boolean staff = "STAFF".equals(n.getAudience()) && user.getRole().isStaff();
            if (mine || staff) {
                out.add(n);
            }
        }
        return out;
    }

    public void markAllRead(User user) {
        for (Notification n : forUser(user, KEEP)) {
            n.markRead();
        }
    }
}

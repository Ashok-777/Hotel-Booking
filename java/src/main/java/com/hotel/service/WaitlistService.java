package com.hotel.service;

import com.hotel.model.Booking;
import com.hotel.model.Role;
import com.hotel.model.RoomType;
import com.hotel.model.User;
import com.hotel.model.WaitStatus;
import com.hotel.model.WaitlistEntry;
import com.hotel.repo.Repository;
import com.hotel.util.ApiException;
import com.hotel.util.Clock;
import com.hotel.util.DateUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * First-come-first-served waitlist. Whenever rooms are freed (cancellation, date change,
 * check-out, new or reactivated room) {@link #process()} promotes the oldest eligible entry
 * to a confirmed booking and notifies the guest.
 */
public class WaitlistService {
    private final Repository repo;
    private final Clock clock;
    private final BookingService bookings;
    private final NotificationService notifications;

    public WaitlistService(Repository repo, Clock clock, BookingService bookings,
            NotificationService notifications) {
        this.repo = repo;
        this.clock = clock;
        this.bookings = bookings;
        this.notifications = notifications;
    }

    public WaitlistEntry join(int guestId, int typeId, int in, int out, int guests) {
        bookings.validateStay(in, out, guests);
        User guest = repo.user(guestId);
        if (guest == null || guest.getRole() != Role.GUEST) {
            throw new ApiException("NOT_FOUND", "Guest not found");
        }
        RoomType type = repo.type(typeId);
        if (type == null) {
            throw new ApiException("NOT_FOUND", "Room type not found");
        }
        if (guests > type.getCapacity()) {
            throw new ApiException("VALIDATION", type.getName() + " sleeps up to " + type.getCapacity() + " guests");
        }
        if (!RoomCalendar.freeRooms(repo, typeId, in, out, 0).isEmpty()) {
            throw new ApiException("AVAILABLE", "Rooms are available for these dates - please book directly");
        }
        for (WaitlistEntry w : repo.state().getWaitlist()) {
            if (w.getStatus() == WaitStatus.WAITING && w.getGuestId() == guestId && w.getTypeId() == typeId
                    && w.getCheckIn() == in && w.getCheckOut() == out) {
                throw new ApiException("DUPLICATE", "You are already on the waitlist for these dates");
            }
        }
        WaitlistEntry e = new WaitlistEntry(repo.nextId(), guestId, typeId, in, out, guests, clock.now());
        repo.state().getWaitlist().add(e);
        notifications.toUser(guestId, "info", "Added to waitlist", type.getName() + ", " + DateUtil.format(in)
                + " to " + DateUtil.format(out) + ". We will book it automatically if a room frees up.");
        notifications.toStaff("info", "Waitlist: " + guest.getName(), type.getName() + ", " + DateUtil.format(in)
                + " to " + DateUtil.format(out));
        return e;
    }

    public WaitlistEntry cancel(int id, User actor) {
        WaitlistEntry found = null;
        for (WaitlistEntry w : repo.state().getWaitlist()) {
            if (w.getId() == id) {
                found = w;
            }
        }
        if (found == null) {
            throw new ApiException("NOT_FOUND", "Waitlist entry not found");
        }
        if (!actor.getRole().isStaff() && found.getGuestId() != actor.getId()) {
            throw new ApiException("FORBIDDEN", "This entry belongs to another guest");
        }
        if (found.getStatus() != WaitStatus.WAITING) {
            throw new ApiException("STATE", "This entry is no longer waiting");
        }
        found.cancel();
        return found;
    }

    /** Promotes waiting entries, oldest first, while rooms are available. Returns how many were promoted. */
    public int process() {
        int promoted = 0;
        List<WaitlistEntry> snapshot = new ArrayList<>(repo.state().getWaitlist());
        for (WaitlistEntry e : snapshot) {
            if (e.getStatus() != WaitStatus.WAITING) {
                continue;
            }
            if (e.getCheckIn() < clock.today()) {
                e.cancel();
                notifications.toUser(e.getGuestId(), "warning", "Waitlist expired",
                        "The dates you waited for have passed.");
                continue;
            }
            if (RoomCalendar.freeRooms(repo, e.getTypeId(), e.getCheckIn(), e.getCheckOut(), 0).isEmpty()) {
                continue;
            }
            try {
                Booking b = bookings.book(e.getGuestId(), e.getTypeId(), 0, e.getCheckIn(), e.getCheckOut(),
                        e.getGuests(), "WAITLIST", "Promoted from the waitlist");
                e.promote(b.getId());
                promoted++;
                notifications.toUser(e.getGuestId(), "success", "A room opened up for you!",
                        "Your waitlist request is now booking " + b.getCode() + " ("
                                + DateUtil.format(e.getCheckIn()) + " to " + DateUtil.format(e.getCheckOut()) + ").");
                notifications.toStaff("success", "Waitlist promoted", "Booking " + b.getCode()
                        + " was created automatically from the waitlist.");
            } catch (ApiException ex) {
                // Not bookable after all (for example the guest was removed); leave the entry waiting.
            }
        }
        return promoted;
    }
}

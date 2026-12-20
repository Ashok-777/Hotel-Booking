package com.hotel;

import com.hotel.repo.Repository;
import com.hotel.service.AuthService;
import com.hotel.service.BookingService;
import com.hotel.service.CatalogService;
import com.hotel.service.NotificationService;
import com.hotel.service.PricingService;
import com.hotel.service.ReportService;
import com.hotel.service.WaitlistService;
import com.hotel.util.Clock;

/** Composition root: wires the repository and services together. */
public final class Hotel {
    public final Clock clock;
    public final Repository repo;
    public final NotificationService notifications;
    public final PricingService pricing;
    public final BookingService bookings;
    public final WaitlistService waitlist;
    public final AuthService auth;
    public final CatalogService catalog;
    public final ReportService reports;

    public Hotel(Clock clock) {
        this.clock = clock;
        this.repo = new Repository();
        this.notifications = new NotificationService(repo, clock);
        this.pricing = new PricingService(repo);
        this.bookings = new BookingService(repo, clock, pricing, notifications);
        this.waitlist = new WaitlistService(repo, clock, bookings, notifications);
        this.auth = new AuthService(repo, clock);
        this.catalog = new CatalogService(repo, clock);
        this.reports = new ReportService(repo, clock, bookings);
        final WaitlistService wl = waitlist;
        Runnable promote = new Runnable() {
            @Override
            public void run() {
                wl.process();
            }
        };
        bookings.setOnInventoryFreed(promote);
        catalog.setOnInventoryChanged(promote);
    }
}

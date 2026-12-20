package com.hotel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Drives the same JSON interface the browser uses. */
class ApiTest {
    private static final String TODAY = "2027-03-01";

    private final Api api = new Api();

    private Args call(String method, Object... kv) {
        Map<String, Object> args = Json.obj(kv);
        args.put("_today", TODAY);
        return Args.parse(api.call(method, Json.stringify(args)));
    }

    private Args callAs(int uid, String method, Object... kv) {
        Map<String, Object> args = Json.obj(kv);
        args.put("_today", TODAY);
        args.put("_uid", uid);
        return Args.parse(api.call(method, Json.stringify(args)));
    }

    @SuppressWarnings("unchecked")
    private static Args data(Args envelope) {
        return new Args((Map<String, Object>) envelope.raw().get("data"));
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Args envelope) {
        return (List<Object>) envelope.raw().get("data");
    }

    private int setupAdmin() {
        Args r = call("setup", "hotelName", "Sea View", "name", "Admin", "email", "admin@test.com", "password",
                "secret1");
        assertTrue(r.bool("ok", false));
        return data(r).sub("user").reqInt("id");
    }

    @Test
    void statusReportsSetupState() {
        assertFalse(data(call("status")).bool("setupDone", true));
        setupAdmin();
        Args s = data(call("status"));
        assertTrue(s.bool("setupDone", false));
        assertEquals("Sea View", s.str("hotelName", ""));
    }

    @Test
    void setupCanOnlyRunOnce() {
        setupAdmin();
        Args again = call("setup", "hotelName", "X", "name", "B", "email", "b@test.com", "password", "secret1");
        assertFalse(again.bool("ok", true));
    }

    @Test
    void permissionsAreEnforced() {
        int admin = setupAdmin();
        Args reg = call("register", "name", "Asha", "email", "asha@test.com", "password", "secret1");
        int guest = data(reg).sub("user").reqInt("id");

        assertEquals("AUTH", call("search", "checkIn", "2027-03-05", "checkOut", "2027-03-06").str("code", ""));
        assertEquals("FORBIDDEN", callAs(guest, "saveType", "name", "Suite", "basePrice", 1000, "capacity", 2)
                .str("code", ""));
        assertEquals("FORBIDDEN", callAs(guest, "dashboard").str("code", ""));
        assertTrue(callAs(admin, "listStaff").bool("ok", false));
        assertEquals("FORBIDDEN", callAs(guest, "listStaff").str("code", ""));
        assertTrue(callAs(admin, "dashboard").bool("ok", false));
        assertEquals("NOT_FOUND", call("nope").str("code", ""));
    }

    @Test
    void fullBookingFlowThroughJson() {
        int admin = setupAdmin();
        Args type = callAs(admin, "saveType", "name", "Deluxe", "basePrice", 100000, "capacity", 2, "amenities",
                java.util.Arrays.asList("WiFi", "AC"));
        int typeId = data(type).reqInt("id");
        assertTrue(callAs(admin, "saveRoom", "number", "101", "typeId", typeId, "floor", 1).bool("ok", false));
        int guest = data(call("register", "name", "Asha", "email", "asha@test.com", "password", "secret1"))
                .sub("user").reqInt("id");

        Args search = callAs(guest, "search", "checkIn", "2027-03-02", "checkOut", "2027-03-04", "guests", 2);
        List<Object> results = list(search);
        assertEquals(1, results.size());

        Args booked = callAs(guest, "book", "typeId", typeId, "checkIn", "2027-03-02", "checkOut", "2027-03-04",
                "guests", 2);
        assertTrue(booked.bool("ok", false));
        assertTrue(booked.bool("dirty", false));
        assertEquals(224000L, data(booked).lng("total", 0));
        assertEquals("CONFIRMED", data(booked).str("status", ""));

        Args clash = callAs(guest, "book", "typeId", typeId, "checkIn", "2027-03-03", "checkOut", "2027-03-05");
        assertFalse(clash.bool("ok", true));
        assertEquals("NO_AVAILABILITY", clash.str("code", ""));

        assertEquals(1, list(callAs(guest, "myBookings")).size());
        Args notifications = data(callAs(guest, "notifications"));
        assertTrue(notifications.integer("unread", 0) >= 1);

        Args dash = data(callAs(admin, "dashboard"));
        assertEquals(1, dash.integer("totalBookings", 0));
        assertTrue(dash.lng("revenueBooked", 0) > 0);

        String csv = (String) callAs(admin, "exportCsv").raw().get("data");
        assertTrue(csv.startsWith("Code,Guest"));
        assertTrue(csv.contains("Asha"));
    }

    @Test
    void failedMutationLeavesNoTrace() {
        int admin = setupAdmin();
        int typeId = data(callAs(admin, "saveType", "name", "Deluxe", "basePrice", 100000, "capacity", 2)).reqInt("id");
        callAs(admin, "saveRoom", "number", "101", "typeId", typeId);
        String before = (String) call("dump").raw().get("data");
        Args bad = callAs(admin, "saveRoom", "number", "101", "typeId", typeId); // duplicate
        assertFalse(bad.bool("ok", true));
        assertEquals(before, call("dump").raw().get("data"));
    }

    @Test
    void stateSurvivesDumpAndLoad() {
        int admin = setupAdmin();
        int typeId = data(callAs(admin, "saveType", "name", "Deluxe", "basePrice", 100000, "capacity", 2)).reqInt("id");
        callAs(admin, "saveRoom", "number", "101", "typeId", typeId);
        int guest = data(call("register", "name", "Asha", "email", "asha@test.com", "password", "secret1"))
                .sub("user").reqInt("id");
        callAs(guest, "book", "typeId", typeId, "checkIn", "2027-03-02", "checkOut", "2027-03-03");
        String dump = (String) call("dump").raw().get("data");

        Api fresh = new Api();
        Map<String, Object> args = Json.obj("state", dump);
        assertTrue(Args.parse(fresh.call("load", Json.stringify(args))).bool("ok", false));
        Map<String, Object> login = Json.obj("email", "asha@test.com", "password", "secret1", "_today", TODAY);
        Args ok = Args.parse(fresh.call("login", Json.stringify(login)));
        assertTrue(ok.bool("ok", false));
        assertEquals(guest, data(ok).sub("user").reqInt("id"));
        assertEquals(dump, (String) Args.parse(fresh.call("dump", "{}")).raw().get("data"));

        Map<String, Object> wrong = Json.obj("email", "asha@test.com", "password", "nope", "_today", TODAY);
        assertEquals("AUTH", Args.parse(fresh.call("login", Json.stringify(wrong))).str("code", ""));
    }

    @Test
    void walkInGuestCanClaimTheAccountLater() {
        int admin = setupAdmin();
        Args walkIn = callAs(admin, "createGuest", "name", "Ravi", "email", "ravi@test.com", "phone", "999");
        assertTrue(data(walkIn).bool("walkIn", false));
        Map<String, Object> noPw = Json.obj("email", "ravi@test.com", "password", "", "_today", TODAY);
        assertFalse(Args.parse(api.call("login", Json.stringify(noPw))).bool("ok", true));

        Args claim = call("register", "name", "Ravi K", "email", "ravi@test.com", "password", "secret1");
        assertTrue(claim.bool("ok", false));
        assertFalse(data(claim).sub("user").bool("walkIn", true));
        assertNotNull(data(claim).sub("user").str("id", null));
    }

    @Test
    void malformedRequestsAreReportedNotThrown() {
        Args r = Args.parse(api.call("status", "{not json"));
        assertFalse(r.bool("ok", true));
        assertEquals(false, r.raw().get("ok"));
    }
}

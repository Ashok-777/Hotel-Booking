package com.hotel.service;

import com.hotel.model.Role;
import com.hotel.model.User;
import com.hotel.repo.Repository;
import com.hotel.util.ApiException;
import com.hotel.util.Args;
import com.hotel.util.Clock;

/**
 * Accounts and sign-in. Passwords are salted and hashed, but this is a browser-only demo:
 * the data lives in the visitor's own localStorage, so it is not real security.
 */
public class AuthService {
    private final Repository repo;
    private final Clock clock;

    public AuthService(Repository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public boolean isSetupDone() {
        return !repo.state().getUsers().isEmpty();
    }

    public User setup(Args a) {
        if (isSetupDone()) {
            throw new ApiException("STATE", "This hotel is already set up");
        }
        String hotel = a.req("hotelName");
        User admin = createUser(a.req("name"), a.req("email"), a.str("phone", ""), a.req("password"), Role.ADMIN);
        repo.state().getSettings().setHotelName(hotel);
        if (a.has("taxPercent") || a.has("currency")) {
            repo.state().getSettings().update(a);
        }
        return admin;
    }

    public User login(String email, String password) {
        User u = repo.userByEmail(email == null ? "" : email.trim());
        if (u == null || !u.canLogin() || !hash(u.getSalt(), password == null ? "" : password).equals(u.getHash())) {
            throw new ApiException("AUTH", "Invalid email or password");
        }
        return u;
    }

    public User register(String name, String email, String phone, String password) {
        User existing = repo.userByEmail(email == null ? "" : email.trim());
        if (existing != null && !existing.canLogin() && existing.getRole() == Role.GUEST) {
            checkPassword(password);
            String salt = newSalt();
            existing.claim(checkName(name), phone, salt, hash(salt, password));
            return existing;
        }
        return createUser(name, email, phone, password, Role.GUEST);
    }

    public User createStaff(String name, String email, String password) {
        return createUser(name, email, "", password, Role.RECEPTIONIST);
    }

    /** Guest record created by staff for a walk-in or phone booking. They can claim it later by registering. */
    public User createWalkIn(String name, String email, String phone) {
        String cleanEmail = checkEmail(email);
        User existing = repo.userByEmail(cleanEmail);
        if (existing != null) {
            if (existing.getRole() == Role.GUEST) {
                return existing;
            }
            throw new ApiException("DUPLICATE", "That email belongs to a staff account");
        }
        User u = new User(repo.nextId(), checkName(name), cleanEmail, phone == null ? "" : phone, Role.GUEST, "", "",
                clock.now());
        repo.state().getUsers().add(u);
        return u;
    }

    private User createUser(String name, String email, String phone, String password, Role role) {
        String cleanEmail = checkEmail(email);
        if (repo.userByEmail(cleanEmail) != null) {
            throw new ApiException("DUPLICATE", "An account with this email already exists");
        }
        checkPassword(password);
        String salt = newSalt();
        User u = new User(repo.nextId(), checkName(name), cleanEmail, phone == null ? "" : phone, role, salt,
                hash(salt, password), clock.now());
        repo.state().getUsers().add(u);
        return u;
    }

    private static String checkName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 60) {
            throw new ApiException("VALIDATION", "Name is required (60 characters max)");
        }
        return n;
    }

    private static String checkEmail(String email) {
        String e = email == null ? "" : email.trim().toLowerCase();
        int at = e.indexOf('@');
        if (e.length() > 80 || at < 1 || e.indexOf('.', at) < at + 2 || e.endsWith(".") || e.indexOf(' ') >= 0) {
            throw new ApiException("VALIDATION", "Enter a valid email address");
        }
        return e;
    }

    private static void checkPassword(String password) {
        if (password == null || password.length() < 6) {
            throw new ApiException("VALIDATION", "Password must be at least 6 characters");
        }
    }

    private static String newSalt() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            sb.append(Integer.toString((int) (Math.random() * 36), 36));
        }
        return sb.toString();
    }

    /** Iterated 64-bit FNV-1a over salt+password, two lanes. Fine for a demo, not for production. */
    static String hash(String salt, String password) {
        String data = salt + "|" + password + "|hotel-booking";
        long h1 = 0xcbf29ce484222325L;
        long h2 = 0x84222325cbf29ce4L;
        for (int round = 0; round < 3000; round++) {
            for (int i = 0; i < data.length(); i++) {
                h1 ^= data.charAt(i);
                h1 *= 0x100000001b3L;
                h2 ^= data.charAt(data.length() - 1 - i);
                h2 *= 0x100000001b3L;
            }
            h1 ^= round;
            h2 += h1;
        }
        return Long.toHexString(h1) + Long.toHexString(h2);
    }
}

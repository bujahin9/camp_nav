package com.campus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@SpringBootApplication
@RestController
@RequestMapping("/api")
public class CampusApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusApplication.class, args);
    }

    public static class Room {
        public String code;
        public String building;
        public int floor;
        public String facilities;
        public boolean accessible;

        // Needed so Spring (Jackson) can build a Room from the JSON request body
        public Room() {
        }

        public Room(String code, String building, int floor, String facilities, boolean accessible) {
            this.code = code;
            this.building = building;
            this.floor = floor;
            this.facilities = facilities;
            this.accessible = accessible;
        }
    }

    // We made this static so our Tests can use it easily
    private static final List<Room> rooms = new CopyOnWriteArrayList<>(List.of(
        new Room("T2.04", "T Block", 2, "Lecture hall", true),
        new Room("T2.05", "T Block", 2, "Seminar room", true),
        new Room("A1.01", "A Block", 1, "Reception", true),
        new Room("A1.02", "A Block", 1, "Cafe", true),
        new Room("L3.10", "Library", 3, "Study space", true),
        new Room("L1.05", "Library", 1, "Toilets", true),
        new Room("C2.15", "C Block", 2, "Computer lab", false),
        new Room("C2.16", "C Block", 2, "Computer lab", false)
    ));

    @GetMapping("/search")
    public List<Room> search(@RequestParam(defaultValue = "") String q,
                             @RequestParam(defaultValue = "false") boolean accessible) {
        String query = q.trim().toLowerCase();
        List<Room> results = new ArrayList<>();

        for (Room room : rooms) {
            boolean matches = room.code.toLowerCase().contains(query) ||
                              room.building.toLowerCase().contains(query) ||
                              room.facilities.toLowerCase().contains(query);

            if (accessible && !room.accessible) {
                matches = false;
            }

            if (matches) {
                results.add(room);
            }
        }
        return results;
    }

    // --- ADMIN LOGIN / SECURITY ---
    // Admin account. The password is stored only as a SHA-256 hash, never as plain text.
    private static final String ADMIN_ID = "ADMIN";
    private static final String ADMIN_PASSWORD_SHA256 =
            "ef797c8118f02dfb649607dd5d3f8c7623048c9c063d532cc95c5ed7a898a64f";

    // How long a login lasts before the admin must sign in again
    private static final Duration SESSION_LENGTH = Duration.ofHours(1);

    // Active admin sessions: session key -> expiry time
    private static final Map<String, Instant> sessions = new ConcurrentHashMap<>();

    public static class LoginRequest {
        public String id;
        public String password;
    }

    private static String sha256Hex(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static boolean credentialsValid(String id, String password) {
        if (id == null || password == null) {
            return false;
        }
        boolean idOk = ADMIN_ID.equals(id.trim());
        // Constant-time comparison so the check doesn't leak timing information
        boolean passwordOk = MessageDigest.isEqual(
                sha256Hex(password).getBytes(StandardCharsets.UTF_8),
                ADMIN_PASSWORD_SHA256.getBytes(StandardCharsets.UTF_8));
        return idOk && passwordOk;
    }

    // Reads "Authorization: Bearer <session key>" and returns the key, or null
    private static String sessionKeyFrom(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return authHeader.substring("Bearer ".length()).trim();
    }

    private static boolean isAdmin(String authHeader) {
        String key = sessionKeyFrom(authHeader);
        if (key == null) {
            return false;
        }
        Instant expiry = sessions.get(key);
        if (expiry == null) {
            return false;
        }
        if (Instant.now().isAfter(expiry)) {
            sessions.remove(key);
            return false;
        }
        return true;
    }

    // Admin login: send {"id": "...", "password": "..."}; returns {"token": "<session key>"}
    @PostMapping("/admin/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody LoginRequest request) {
        if (request == null || !credentialsValid(request.id, request.password)) {
            return new ResponseEntity<>(Map.of("error", "Invalid ID or password"), HttpStatus.UNAUTHORIZED);
        }
        String key = UUID.randomUUID().toString();
        sessions.put(key, Instant.now().plus(SESSION_LENGTH));
        return new ResponseEntity<>(Map.of("token", key), HttpStatus.OK);
    }

    // Admin logout: ends the session so the key can't be used again
    @PostMapping("/admin/logout")
    public ResponseEntity<String> logout(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        String key = sessionKeyFrom(authHeader);
        if (key != null) {
            sessions.remove(key);
        }
        return new ResponseEntity<>("Logged out", HttpStatus.OK);
    }

    // Lets the web page check whether its saved session is still valid
    @GetMapping("/admin/verify")
    public ResponseEntity<String> verifyAdmin(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (!isAdmin(authHeader)) {
            return new ResponseEntity<>("Unauthorized: please log in", HttpStatus.UNAUTHORIZED);
        }
        return new ResponseEntity<>("Session valid", HttpStatus.OK);
    }

    @PostMapping("/admin/add-room")
    public ResponseEntity<String> addRoom(@RequestHeader(value = "Authorization", required = false) String authHeader,
                                          @RequestBody Room newRoom) {

        // Authentication Check: must be logged in as admin
        if (!isAdmin(authHeader)) {
            return new ResponseEntity<>("Unauthorized: please log in as admin", HttpStatus.UNAUTHORIZED);
        }

        // Validate the incoming room so we don't store incomplete data
        if (newRoom == null || isBlank(newRoom.code) || isBlank(newRoom.building) || isBlank(newRoom.facilities)) {
            return new ResponseEntity<>("Bad request: code, building and facilities are required", HttpStatus.BAD_REQUEST);
        }
        if (newRoom.floor < 0) {
            return new ResponseEntity<>("Bad request: floor cannot be negative", HttpStatus.BAD_REQUEST);
        }

        newRoom.code = newRoom.code.trim();
        newRoom.building = newRoom.building.trim();
        newRoom.facilities = newRoom.facilities.trim();

        // Don't allow two rooms with the same code
        synchronized (rooms) {
            for (Room room : rooms) {
                if (room.code.equalsIgnoreCase(newRoom.code)) {
                    return new ResponseEntity<>("Conflict: a room with code " + newRoom.code + " already exists", HttpStatus.CONFLICT);
                }
            }
            rooms.add(newRoom);
        }
        return new ResponseEntity<>("Room added successfully", HttpStatus.OK);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

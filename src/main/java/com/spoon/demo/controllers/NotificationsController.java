package com.spoon.demo.controllers;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;

@RestController
public class NotificationsController {

    private final GroupsController1_3 groupsController;

    public NotificationsController(GroupsController1_3 groupsController) {
        this.groupsController = groupsController;
    }

    private static final Path NOTIF_PATH = Path.of("data", "notifications.txt");
    private static final Object LOCK = new Object();

    // storage format (pipe-delimited, fields escaped): id|target|killer|ts|ack|response|responseTs

    private static String esc(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("|", "\\|"); }
    private static String unesc(String s) { return s == null ? "" : s.replace("\\|", "|").replace("\\\\", "\\"); }

    @PostMapping("/kill")
    public ResponseEntity<?> createKill(@RequestBody Map<String, Object> body, HttpSession session) {
        Object killerObj = session.getAttribute("account");
        if (killerObj == null) return ResponseEntity.status(401).body(Map.of("ok", false, "message", "not logged in"));
        String killer = String.valueOf(killerObj);
        String target = body.getOrDefault("account", "").toString();
        if (target.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "target account required"));

        // prevent kills of users in same group/team
        try {
            List<com.spoon.demo.model.Group> groups = groupsController.listGroups(false);
            String killerGroup = null;
            String targetGroup = null;
            for (com.spoon.demo.model.Group g : groups) {
                if (g.getStudents() == null) continue;
                for (com.spoon.demo.model.Student s : g.getStudents()) {
                    if (s == null) continue;
                    if (s.getEmail() != null && s.getEmail().equalsIgnoreCase(killer)) killerGroup = g.getName();
                    if (s.getEmail() != null && s.getEmail().equalsIgnoreCase(target)) targetGroup = g.getName();
                }
            }
            if (killerGroup != null && killerGroup.equals(targetGroup)) {
                return ResponseEntity.status(403).body(Map.of("ok", false, "message", "cannot tap out members of your own team"));
            }
        } catch (Exception ignored) {}

        String id = UUID.randomUUID().toString();
        long ts = Instant.now().toEpochMilli();
        String line = esc(id) + "|" + esc(target) + "|" + esc(killer) + "|" + ts + "|" + "false" + "|" + "" + "|" + "";

        synchronized (LOCK) {
            try {
                if (!Files.exists(NOTIF_PATH.getParent())) Files.createDirectories(NOTIF_PATH.getParent());
                Files.writeString(NOTIF_PATH, line + System.lineSeparator(), StandardCharsets.UTF_8, Files.exists(NOTIF_PATH) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
            } catch (Exception e) {
                e.printStackTrace();
                return ResponseEntity.status(500).body(Map.of("ok", false, "message", e.getMessage()));
            }
        }

        return ResponseEntity.ok(Map.of("ok", true, "id", id));
    }

    @PostMapping("/notifications/respond")
    public ResponseEntity<?> respond(@RequestBody Map<String, Object> body, HttpSession session) {
        Object acctObj = session.getAttribute("account");
        if (acctObj == null) return ResponseEntity.status(401).body(Map.of("ok", false, "message", "not logged in"));
        String acct = String.valueOf(acctObj);
        String id = String.valueOf(body.getOrDefault("id", ""));
        String resp = String.valueOf(body.getOrDefault("response", "")).toLowerCase();
        if (id.isBlank() || resp.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "id and response required"));

        synchronized (LOCK) {
            try {
                List<String> lines = new ArrayList<>();
                if (Files.exists(NOTIF_PATH)) lines = Files.readAllLines(NOTIF_PATH, StandardCharsets.UTF_8);
                boolean found = false;
                List<String> out = new ArrayList<>();
                for (String l : lines) {
                    String[] parts = splitEscaped(l);
                    if (parts.length < 4) { out.add(l); continue; }
                    String nid = unesc(parts[0]);
                    String target = unesc(parts[1]);
                    String killer = unesc(parts[2]);
                    if (!nid.equals(id)) { out.add(l); continue; }
                    // only target may respond
                    if (!acct.equalsIgnoreCase(target)) return ResponseEntity.status(403).body(Map.of("ok", false, "message", "not allowed"));
                    found = true;
                    String ts = parts[3];
                    String ack = "true";
                    String responseTs = String.valueOf(Instant.now().toEpochMilli());
                    String newLine = esc(nid) + "|" + esc(target) + "|" + esc(killer) + "|" + ts + "|" + ack + "|" + esc(resp) + "|" + responseTs;
                    out.add(newLine);
                    // if yes, mark account out
                    if ("yes".equals(resp)) {
                        try { markAccountOut(target); } catch (Exception e) { e.printStackTrace(); }
                    }
                }
                if (!found) return ResponseEntity.status(404).body(Map.of("ok", false, "message", "not found"));
                Files.write(NOTIF_PATH, out, StandardCharsets.UTF_8);
            } catch (Exception e) {
                e.printStackTrace();
                return ResponseEntity.status(500).body(Map.of("ok", false, "message", e.getMessage()));
            }
        }

        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/notifications/list")
    public ResponseEntity<?> listNotifications(HttpSession session) {
        Object acctObj = session.getAttribute("account");
        if (acctObj == null) return ResponseEntity.status(401).body(Map.of("ok", false, "message", "not logged in"));
        String acct = String.valueOf(acctObj);

        synchronized (LOCK) {
            try {
                List<String> lines = new ArrayList<>();
                if (Files.exists(NOTIF_PATH)) lines = Files.readAllLines(NOTIF_PATH, StandardCharsets.UTF_8);
                List<Map<String, Object>> out = new ArrayList<>();
                for (String l : lines) {
                    if (l == null || l.trim().isEmpty()) continue;
                    String[] parts = splitEscaped(l);
                    // expect: id|target|killer|ts|ack|response|responseTs
                    String id = unesc(parts.length > 0 ? parts[0] : "");
                    String target = unesc(parts.length > 1 ? parts[1] : "");
                    String killer = unesc(parts.length > 2 ? parts[2] : "");
                    String ts = parts.length > 3 ? parts[3] : "";
                    String ack = parts.length > 4 ? parts[4] : "false";
                    // ignore response and responseTs for listing pending notifications
                    // only include notifications targeted to this account and not yet acknowledged
                    if (target.equalsIgnoreCase(acct) && (ack == null || ack.equalsIgnoreCase("false"))) {
                        out.add(Map.of("ok", true, "id", id, "target", target, "killer", killer, "ts", ts));
                    }
                }
                return ResponseEntity.ok(out);
            } catch (Exception e) {
                e.printStackTrace();
                return ResponseEntity.status(500).body(Map.of("ok", false, "message", e.getMessage()));
            }
        }
    }

    private static String[] splitEscaped(String s) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean esc = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (esc) { cur.append(c); esc = false; continue; }
            if (c == '\\') { esc = true; continue; }
            if (c == '|') { parts.add(cur.toString()); cur.setLength(0); continue; }
            cur.append(c);
        }
        parts.add(cur.toString());
        return parts.toArray(new String[0]);
    }

    private void markAccountOut(String accountEmail) throws Exception {
        Path[] candidates = new Path[] {
                Path.of("src", "main", "resources", "static", "accounts.csv"),
                Path.of("static", "accounts.csv"),
                Path.of("accounts.csv")
        };
        for (Path p : candidates) {
            try {
                if (!Files.exists(p)) continue;
                List<String> lines = Files.readAllLines(p);
                List<String> out = new ArrayList<>();
                for (String line : lines) {
                    String orig = line;
                    String l = line.trim();
                    if (l.isEmpty()) { out.add(orig); continue; }
                    String[] cols = l.split(",");
                    for (int i = 0; i < cols.length; i++) cols[i] = cols[i].trim().replaceAll("^\"|\"$", "");
                    if (cols.length >= 3) {
                        String email = cols[2];
                        if (email.equalsIgnoreCase(accountEmail)) {
                            List<String> newCols = new ArrayList<>();
                            for (int i = 0; i < cols.length; i++) newCols.add(cols[i]);
                            while (newCols.size() < 6) newCols.add("");
                            newCols.set(4, "false");
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < newCols.size(); i++) {
                                if (i > 0) sb.append(',');
                                sb.append(newCols.get(i));
                            }
                            out.add(sb.toString());
                            continue;
                        }
                    }
                    out.add(orig);
                }
                Files.write(p, out, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
        }
    }
}

package com.spoon.demo.controllers;

import com.spoon.demo.model.Student;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpSession;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.StandardOpenOption;

@RestController
public class LoginController {

    // If accounts.csv contains a shared default hash for new accounts, treat that as "needs setup"
    private static final String DEFAULT_PASSWORD_HASH = "75K3eLr+dx6JJFuJ7LwIpEpOFmwGZZkRiB84PURz6U8="; // common placeholder found in csv

    // Simple contract:
    // POST /login { "account": "email or last, first", "password": "..." }
    // On success: { ok: true, name: "Last, First" } and an HTTP session is created.

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body, HttpSession session) {
        String acct = body.getOrDefault("account", "").trim();
        String password = body.getOrDefault("password", "");
        if (acct.isBlank() || password.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "account and password required"));

        try {
            // Read accounts.csv from working locations (same as AccountController)
            Path[] candidates = new Path[] {
                    Path.of("src", "main", "resources", "static", "accounts.csv"),
                    Path.of("static", "accounts.csv"),
                    Path.of("accounts.csv")
            };
            Map<String, String> accountToHash = new HashMap<>();
            for (Path p : candidates) {
                if (p.toFile().exists()) {
                    try (BufferedReader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            line = line.trim();
                            if (line.isEmpty()) continue;
                            // expected: last,first,email,teamColor,alive,kills,passwordOrHash
                            String[] cols = line.split(",");
                            for (int i = 0; i < cols.length; i++) cols[i] = cols[i].trim().replaceAll("^\"|\"$", "");
                            if (cols.length < 6) continue;
                            String last = cols[0];
                            String first = cols[1];
                            String email = cols[2];
                            String teamColor = (cols.length >= 4) ? cols[3] : "";
                            String aliveStr = (cols.length >= 5) ? cols[4] : "";
                            String killsStr = (cols.length >= 6) ? cols[5] : "0";
                            String pwd = (cols.length >= 7) ? cols[6] : (cols.length >= 6 ? cols[5] : "");
                            String key = email.isBlank() ? (last + ", " + first) : email;
                            accountToHash.put(key.toLowerCase(), pwd);
                            // store team color mapping in session-scoped map via a dedicated key (we'll attach at login)
                            accountToHash.put(key.toLowerCase() + "::teamColor", teamColor);
                            accountToHash.put(key.toLowerCase() + "::alive", aliveStr);
                            accountToHash.put(key.toLowerCase() + "::kills", killsStr);
                        }
                    } catch (Exception ignored) {}
                }
            }

            String lookup = acct.toLowerCase();
            String stored = accountToHash.get(lookup);
            if (stored == null) {
                // try matching by display name normalization
                for (String k : accountToHash.keySet()) {
                    if (k.equalsIgnoreCase(lookup)) { stored = accountToHash.get(k); break; }
                }
            }

            if (stored == null) return ResponseEntity.status(403).body(Map.of("ok", false, "message", "unknown account"));

            boolean ok = verifyPassword(password, stored);
            if (!ok) return ResponseEntity.status(403).body(Map.of("ok", false, "message", "invalid credentials"));

            // Map to a Student for convenience (by email or name) -- load students
            Student matched = findStudentForAccount(acct);
            String display = matched == null ? acct : (matched.getLastName() + ", " + matched.getFirstName());

            session.setAttribute("account", acct);
            session.setAttribute("display", display);
            // attach team color if present in the loaded map
            String teamKey = lookup + "::teamColor";
            String team = null;
            if (accountToHash.containsKey(teamKey)) team = accountToHash.get(teamKey);
            if (team != null && !team.isBlank()) session.setAttribute("teamColor", team);
            // attach alive/kills if present
            String aliveKey = lookup + "::alive";
            String killsKey = lookup + "::kills";
            if (accountToHash.containsKey(aliveKey)) {
                String a = accountToHash.get(aliveKey);
                session.setAttribute("alive", "true".equalsIgnoreCase(a) || "1".equals(a) );
            }
            if (accountToHash.containsKey(killsKey)) {
                try { session.setAttribute("kills", Integer.parseInt(accountToHash.get(killsKey))); } catch (Exception ignored) {}
            }
            // If this account's stored password equals the default placeholder, indicate the client should prompt
            boolean needsSetup = DEFAULT_PASSWORD_HASH.equals(stored) || (stored != null && stored.isBlank());
            Map<String, Object> resp = new HashMap<>();
            resp.put("ok", true);
            resp.put("name", display);
            if (needsSetup) resp.put("needsPasswordSetup", true);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/setPassword")
    public ResponseEntity<?> setPassword(@RequestBody Map<String, String> body, HttpSession session) {
        String acct = body.getOrDefault("account", "").trim();
        String newPassword = body.getOrDefault("password", "");
        if (acct.isBlank() || newPassword.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "account and password required"));

        // ensure user is logged in as that account
        Object sessAcct = session.getAttribute("account");
        if (sessAcct == null || !String.valueOf(sessAcct).equalsIgnoreCase(acct)) {
            return ResponseEntity.status(403).body(Map.of("ok", false, "message", "not authenticated as that account"));
        }

        try {
            // compute base64-encoded SHA-256 of new password
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(newPassword.getBytes(StandardCharsets.UTF_8));
            String base64 = Base64.getEncoder().encodeToString(digest);

            // candidate files to update (same order used for reading)
            Path[] candidates = new Path[] {
                    Path.of("src", "main", "resources", "static", "accounts.csv"),
                    Path.of("static", "accounts.csv"),
                    Path.of("accounts.csv")
            };

            // For each existing file, replace the matching account's password column
            List<String> updatedFiles = new ArrayList<>();
            for (Path p : candidates) {
                if (!p.toFile().exists()) continue;
                List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
                boolean changed = false;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.isEmpty()) continue;
                    String[] cols = line.split(",", -1);
                    for (int j = 0; j < cols.length; j++) cols[j] = cols[j].trim().replaceAll("^\"|\"$", "");
                    String last = cols.length >= 1 ? cols[0] : "";
                    String first = cols.length >= 2 ? cols[1] : "";
                    String email = cols.length >= 3 ? cols[2] : "";
                    String key = email.isBlank() ? (last + ", " + first) : email;
                    if (key.equalsIgnoreCase(acct)) {
                        // ensure at least 7 columns
                        String[] newCols = new String[Math.max(cols.length, 7)];
                        for (int k = 0; k < newCols.length; k++) newCols[k] = k < cols.length ? cols[k] : "";
                        newCols[newCols.length - 1] = base64; // last column is password/hash
                        // rebuild line (preserve commas)
                        StringBuilder sb = new StringBuilder();
                        for (int k = 0; k < newCols.length; k++) {
                            if (k > 0) sb.append(',');
                            sb.append(newCols[k]);
                        }
                        lines.set(i, sb.toString());
                        changed = true;
                    }
                }
                if (changed) {
                    Files.write(p, lines, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
                    updatedFiles.add(p.toString());
                }
            }

            return ResponseEntity.ok(Map.of("ok", true, "updated", updatedFiles));
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpSession session) {
        Object acct = session.getAttribute("account");
        Object display = session.getAttribute("display");
        if (acct == null) return ResponseEntity.ok(Map.of("ok", false));
        // ensure teamColor is present in session; if not, try to infer from groups assignment
        Object teamObj = session.getAttribute("teamColor");
        if ((teamObj == null || String.valueOf(teamObj).isBlank()) && acct != null) {
            try {
                String acctStr = String.valueOf(acct);
                String inferred = inferTeamColorFromGroups(acctStr);
                if (inferred != null && !inferred.isBlank()) {
                    session.setAttribute("teamColor", inferred);
                    teamObj = inferred;
                }
            } catch (Exception ignored) {}
        }
        Object alive = session.getAttribute("alive");
        Object kills = session.getAttribute("kills");
        Map<String, Object> response = new HashMap<>(Map.of("ok", true, "account", acct, "display", display, "teamColor", teamObj));
        if (alive != null) response.put("alive", alive);
        if (kills != null) response.put("kills", kills);
        return ResponseEntity.ok(response);
    }

    private String inferTeamColorFromGroups(String acct) {
        try {
            java.net.http.HttpClient c = java.net.http.HttpClient.newHttpClient();
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("http://localhost:8080/groups/list?shuffle=false"))
                    .GET().build();
            java.net.http.HttpResponse<String> resp = c.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return null;
            String body = resp.body();
            // quick-and-dirty JSON parse to map emails to group names
            // Use simple contains checks rather than pull in JSON libs to avoid dependencies
            // But we'll use minimal parsing with java.util.regex to find email occurrences and surrounding group name.
            // Simpler approach: parse as JSON via basic tokenization
            // Find occurrences of "name":"GroupName" followed by a students array that contains the email.
            // This is a simple, dependency-free search tuned to the expected output shape.
            // Simple scanner: for each occurrence of "name":"GroupName" find the following 'students' array text
            String lowerBody = body.toLowerCase();
            String target = acct.toLowerCase();
            int idx = 0;
            while (true) {
                int namePos = lowerBody.indexOf("\"name\"", idx);
                if (namePos < 0) break;
                int colon = lowerBody.indexOf(':', namePos);
                if (colon < 0) break;
                int quoteStart = lowerBody.indexOf('"', colon);
                if (quoteStart < 0) break;
                int quoteEnd = lowerBody.indexOf('"', quoteStart + 1);
                if (quoteEnd < 0) break;
                String gname = body.substring(quoteStart + 1, quoteEnd);
                // find 'students' after this name
                int studentsPos = lowerBody.indexOf("\"students\"", quoteEnd);
                if (studentsPos < 0) { idx = quoteEnd + 1; continue; }
                int arrStart = lowerBody.indexOf('[', studentsPos);
                if (arrStart < 0) { idx = quoteEnd + 1; continue; }
                int arrEnd = lowerBody.indexOf(']', arrStart);
                if (arrEnd < 0) { idx = quoteEnd + 1; continue; }
                String studentsBlock = lowerBody.substring(arrStart, arrEnd + 1);
                if (studentsBlock.contains(target)) return gname.toLowerCase();
                idx = arrEnd + 1;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private boolean verifyPassword(String plain, String stored) {
        if (plain == null) plain = "";
        if (stored == null) return false;
        // If stored looks like Base64 of SHA-256 (length 44 with padding '='), check it.
        try {
            if (stored.matches("^[A-Za-z0-9+/]+=*$")) {
                // compare SHA-256(Base64) of the plain password to stored OR stored is Base64(SHA-256(plain)).
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] digest = md.digest(plain.getBytes(StandardCharsets.UTF_8));
                String base64 = Base64.getEncoder().encodeToString(digest);
                if (base64.equals(stored)) return true;
            }
        } catch (Exception ignored) {}
        // fallback: compare plaintext (accounts.csv may contain plaintext passwords)
        return plain.equals(stored);
    }

    private Student findStudentForAccount(String acct) {
        // try to match against students loaded from inputStudents.csv
        try {
            InputStream is = null;
            try { Path p1 = Path.of("static", "inputStudents.csv"); if (p1.toFile().exists()) is = Files.newInputStream(p1); } catch (Exception ignored) {}
            if (is == null) {
                try { Path p2 = Path.of("inputStudents.csv"); if (p2.toFile().exists()) is = Files.newInputStream(p2); } catch (Exception ignored) {}
            }
            if (is == null) is = Thread.currentThread().getContextClassLoader().getResourceAsStream("static/inputStudents.csv");
            if (is == null) {
                try { Path p3 = Path.of("src", "main", "resources", "static", "inputStudents.csv"); if (p3.toFile().exists()) is = Files.newInputStream(p3); } catch (Exception ignored) {}
            }
            if (is == null) return null;

            try (BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                boolean skippedHeader = false;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    if (!skippedHeader) {
                        String low = line.toLowerCase();
                        boolean looksLikeHeader = (low.contains("name") || low.contains("email") || low.contains("first") || low.contains("last")) && !low.contains("@");
                        if (looksLikeHeader) { skippedHeader = true; continue; }
                        if (!skippedHeader && (low.startsWith("last") || low.startsWith("first") || low.contains("header"))) { skippedHeader = true; continue; }
                    }
                    Student s = Student.fromCsv(line);
                    if (s.getEmail() != null && !s.getEmail().isBlank() && s.getEmail().equalsIgnoreCase(acct)) return s;
                    String display = s.getLastName() + ", " + s.getFirstName();
                    if (display.equalsIgnoreCase(acct)) return s;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
}

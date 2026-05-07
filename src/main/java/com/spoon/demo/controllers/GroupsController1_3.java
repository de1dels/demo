package com.spoon.demo.controllers;

import com.spoon.demo.model.Group;
import com.spoon.demo.model.Student;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RestController
class GroupsController1_3 {

    @GetMapping("/groups/list")
    public List<Group> listGroups(@org.springframework.web.bind.annotation.RequestParam(name = "shuffle", defaultValue = "true") boolean shuffle) {
        // create group shells with their names/colors
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(1, "Pink", "#FFC0CB"));
        groups.add(new Group(2, "Purple", "#800080"));
        groups.add(new Group(3, "Blue", "#0000FF"));
        groups.add(new Group(4, "Orange", "#FFA500"));
        groups.add(new Group(5, "Yellow", "#FFFF00"));
        groups.add(new Group(6, "Green", "#008000"));

        // load students and distribute them across the groups
        List<Student> students = loadStudentsFromCsv();
        if (students.isEmpty()) return groups;

        // Read assignments.csv (if present) and honor explicit assignments.
        // assignments.csv expected format: <display>,<groupId> per line
        List<String> assignedLines = new ArrayList<>();
        try {
            Path assignPath = Path.of("assignments.csv");
            if (assignPath.toFile().exists()) {
                assignedLines = Files.readAllLines(assignPath);
            } else {
                Path p2 = Path.of("src", "main", "resources", "static", "assignments.csv");
                if (p2.toFile().exists()) assignedLines = Files.readAllLines(p2);
            }
        } catch (Exception ignored) {}

        // Map of display->groupId for pre-assigned students
        java.util.Map<String, Integer> preassigned = new java.util.HashMap<>();
        for (String line : assignedLines) {
            if (line == null) continue;
            String l = line.trim();
            if (l.isEmpty()) continue;
            // naive CSV split on last comma (student display may contain commas escaped previously)
            int lastComma = l.lastIndexOf(',');
            if (lastComma <= 0) continue;
            String disp = l.substring(0, lastComma).replaceAll("\\\\,", ",").trim();
            String gid = l.substring(lastComma + 1).trim();
            try { preassigned.put(disp, Integer.parseInt(gid)); } catch (Exception ignored) {}
        }

        // Place preassigned students first (matching by display string or email), remove from pool
        List<Student> pool = new ArrayList<>(students);
        java.util.Set<Student> placed = new java.util.HashSet<>();
        for (java.util.Map.Entry<String, Integer> e : preassigned.entrySet()) {
            String disp = e.getKey();
            int gid = Math.max(1, Math.min(groups.size(), e.getValue()));
            // find matching student by display (Last, First) or by email
            Student found = null;
            for (Student s : pool) {
                String display = String.format("%s, %s", s.getLastName(), s.getFirstName());
                if (display.equalsIgnoreCase(disp) || s.getEmail().equalsIgnoreCase(disp) || disp.contains(s.getEmail())) {
                    found = s; break;
                }
            }
            if (found != null) {
                groups.get(gid - 1).addStudent(found);
                placed.add(found);
            }
        }

        // Remove placed from pool
        pool.removeAll(placed);

        // Shuffle or preserve order for the remaining students
        if (shuffle) Collections.shuffle(pool);

        // Calculate desired even distribution across groups (difference at most 1)
        int totalRemaining = pool.size();
        int groupCount = groups.size();
        if (groupCount > 0) {
            int base = totalRemaining / groupCount; // floor
            int extra = totalRemaining % groupCount; // distribute one extra to first `extra` groups

            // However, some groups may already have preassigned students; we want final counts to be as even as possible
            // Compute per-group target sizes considering current sizes
            int[] targets = new int[groupCount];
            for (int i = 0; i < groupCount; i++) {
                targets[i] = base + (i < extra ? 1 : 0);
            }

            // Subtract already-placed students so we know how many more to add to each group
            int[] need = new int[groupCount];
            
            for (int i = 0; i < groupCount; i++) {
                int already = (groups.get(i).getStudents() == null) ? 0 : groups.get(i).getStudents().size();
                int want = targets[i] - already;
                if (want < 0) want = 0; // can't remove preassigned here
                need[i] = want;
            }

            // If due to preassignments we need fewer slots than pool size, just fill sequentially; otherwise fill up to need
            int idx = 0;
            for (int gi = 0; gi < groupCount && idx < pool.size(); gi++) {
                int slots = need[gi];
                for (int s = 0; s < slots && idx < pool.size(); s++) {
                    groups.get(gi).addStudent(pool.get(idx));
                    idx++;
                }
            }

            // If there are still unassigned students (e.g., because many groups were overfull due to preassignments), distribute them round-robin
            int gi = 0;
            while (idx < pool.size()) {
                groups.get(gi % groupCount).addStudent(pool.get(idx));
                idx++;
                gi++;
            }
        }

        return groups;
    }

    private List<Student> loadStudentsFromCsv() {
        List<Student> students = new ArrayList<>();
        InputStream is = null;
        try {
            Path p1 = Path.of("static", "inputStudents.csv");
            if (p1.toFile().exists()) is = Files.newInputStream(p1);
        } catch (Exception ignored) {}
        if (is == null) {
            try {
                Path p2 = Path.of("inputStudents.csv");
                if (p2.toFile().exists()) is = Files.newInputStream(p2);
            } catch (Exception ignored) {}
        }
        if (is == null) {
            is = Thread.currentThread().getContextClassLoader().getResourceAsStream("static/inputStudents.csv");
        }
        if (is == null) {
            try {
                Path p3 = Path.of("src", "main", "resources", "static", "inputStudents.csv");
                if (p3.toFile().exists()) is = Files.newInputStream(p3);
            } catch (Exception ignored) {}
        }

        if (is == null) return students;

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
                students.add(s);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return students;
    }
}

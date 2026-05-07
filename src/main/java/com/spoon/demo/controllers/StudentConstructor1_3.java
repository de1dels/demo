package com.spoon.demo.controllers;

import com.spoon.demo.model.Student;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
public class StudentConstructor1_3 {

    @GetMapping("/groups/random")
    public ResponseEntity<?> randomGroups(@RequestParam(name = "groups", defaultValue = "6") int groupCount) {
        if (groupCount < 1) groupCount = 6;

        List<Student> students = loadStudentsFromCsv();
        List<String> formatted = new ArrayList<>();
        for (Student s : students) {
            formatted.add(String.format("%s, %s", s.getLastName(), s.getFirstName()));
        }

        Collections.shuffle(formatted);

        List<List<String>> groups = new ArrayList<>();
        for (int i = 0; i < groupCount; i++) groups.add(new ArrayList<>());
        for (int i = 0; i < formatted.size(); i++) {
            groups.get(i % groupCount).add(formatted.get(i));
        }

        Map<String, Object> resp = new HashMap<>();
        resp.put("groups", groups);
        resp.put("count", formatted.size());
        resp.put("groupCount", groupCount);
        return ResponseEntity.ok(resp);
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
                    if (looksLikeHeader) {
                        skippedHeader = true;
                        continue;
                    }
                    if (!skippedHeader && (low.startsWith("last") || low.startsWith("first") || low.contains("header"))) {
                        skippedHeader = true;
                        continue;
                    }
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

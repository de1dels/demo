package com.spoon.demo.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@RestController
public class AssignController1_4 {

    @PostMapping("/assign")
    public ResponseEntity<?> assignToGroup(@RequestBody Map<String, String> body) {
        String student = body.getOrDefault("student", "");
        String group = body.getOrDefault("group", "");
        if (student.isBlank() || group.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "student and group required"));
        }

        try {
            String line = String.format("%s,%s\n", student.replaceAll(",", "\\,"), group);
            Path p1 = Path.of("assignments.csv");
            Files.createDirectories(p1.getParent() == null ? Path.of(".") : p1.getParent());
            Files.writeString(p1, line, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            Path p2 = Path.of("src", "main", "resources", "static", "assignments.csv");
            Files.createDirectories(p2.getParent());
            Files.writeString(p2, line, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            return ResponseEntity.ok(Map.of("ok", true, "student", student, "group", group));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", e.getMessage()));
        }
    }
}

package com.spoon.demo.tools;

import com.spoon.demo.model.Student;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Small utility to read the CSV under src/main/resources/static and print parsed Student objects.
 */
public class StudentPrinter {
    public static void main(String[] args) throws Exception {
    // Use a stable, simple resource filename.
    // Source CSV: src/main/resources/static/inputStudents.csv
    String resourcePath = "static/inputStudents.csv";

        // Try a few locations in order:
        // 1) working-dir ./static/inputStudents.csv
        // 2) working-dir ./inputStudents.csv
        // 3) classpath resource static/inputStudents.csv
        // 4) project source src/main/resources/static/inputStudents.csv
        InputStream is = null;
        try {
            Path p1 = Path.of("static", "inputStudents.csv");
            if (p1.toFile().exists()) {
                is = Files.newInputStream(p1);
            }
        } catch (Exception ignored) {}

        if (is == null) {
            try {
                Path p2 = Path.of("inputStudents.csv");
                if (p2.toFile().exists()) is = Files.newInputStream(p2);
            } catch (Exception ignored) {}
        }

        if (is == null) {
            is = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath);
        }

        if (is == null) {
            try {
                Path p3 = Path.of("src", "main", "resources", "static", "inputStudents.csv");
                if (p3.toFile().exists()) is = Files.newInputStream(p3);
            } catch (Exception ignored) {}
        }

        if (is == null) {
            System.err.println("CSV file not found in any known location. Tried: ./static/inputStudents.csv, ./inputStudents.csv, classpath static/inputStudents.csv, src/main/resources/static/inputStudents.csv");
            return;
        }

        try (BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            int count = 0;
            boolean skippedHeader = false;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                // Heuristic: detect a header line and skip it. Header likely contains words like
                // 'name' or 'email' (case-insensitive) and typically does NOT contain an '@'.
                if (!skippedHeader) {
                    String low = line.toLowerCase();
                    boolean looksLikeHeader = (low.contains("name") || low.contains("email") || low.contains("first") || low.contains("last"))
                            && !low.contains("@");
                    if (looksLikeHeader) {
                        skippedHeader = true;
                        continue; // skip this header row
                    }
                    // also if it starts with "last" or "first" or contains 'header' keyword
                    if (!skippedHeader && (low.startsWith("last") || low.startsWith("first") || low.contains("header"))) {
                        skippedHeader = true;
                        continue;
                    }
                }
                Student s = Student.fromCsv(line);
                System.out.println(s);
                count++;
            }
            if (count == 0) System.out.println("No student rows found in CSV.");
            else System.out.println("Printed " + count + " student(s).");
        }
    }
}

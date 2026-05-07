package com.spoon.demo.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

@RestController
public class RandomGroup1_5 {

    @PostMapping("/uploadStudents")
    public ResponseEntity<?> uploadStudents(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "No file provided"));
        }

        String filename = StringUtils.cleanPath(file.getOriginalFilename());
        try (InputStream in = file.getInputStream()) {
            // Try to write to several locations so the file is usable during development and from packaged runs
            // 1) project resources path (useful during development)
            String userDir = System.getProperty("user.dir");
            Path projectStatic = Path.of(userDir, "src", "main", "resources", "static", "inputStudents.csv");
            Files.createDirectories(projectStatic.getParent());
            Files.copy(in, projectStatic, StandardCopyOption.REPLACE_EXISTING);

            // Also write a copy to ./static/inputStudents.csv (working dir) for runtime access
            Path workingStatic = Path.of(userDir, "static", "inputStudents.csv");
            Files.createDirectories(workingStatic.getParent());
            // copy again from the uploaded file stream: reopen
            try (InputStream in2 = file.getInputStream()) {
                Files.copy(in2, workingStatic, StandardCopyOption.REPLACE_EXISTING);
            }

            // And additionally write to ./inputStudents.csv (root working file)
            Path rootFile = Path.of(userDir, "inputStudents.csv");
            try (InputStream in3 = file.getInputStream()) {
                Files.copy(in3, rootFile, StandardCopyOption.REPLACE_EXISTING);
            }

            Map<String, Object> resp = new HashMap<>();
            resp.put("ok", true);
            resp.put("message", "Uploaded and saved as inputStudents.csv");
            resp.put("filename", filename);
            resp.put("paths", new String[]{projectStatic.toString(), workingStatic.toString(), rootFile.toString()});
            return ResponseEntity.ok(resp);

        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }
}

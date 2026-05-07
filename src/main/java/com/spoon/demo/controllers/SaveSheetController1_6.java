package com.spoon.demo.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@RestController
public class SaveSheetController1_6 {

    private final java.util.List<SseEmitter> emitters = new java.util.concurrent.CopyOnWriteArrayList<>();

    @GetMapping("/groups/updates")
    public SseEmitter subscribeUpdates() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        return emitter;
    }

    @PostMapping(value = "/groups/saveSheet", consumes = "text/html")
    public ResponseEntity<?> saveSheet(@RequestBody String html) {
        try {
            String userDir = System.getProperty("user.dir");
            // write saved sheet to a separate file so the dynamic /1.6.html isn't overwritten
            Path projectStatic = Path.of(userDir, "src", "main", "resources", "static", "1.6_saved.html");
            Files.createDirectories(projectStatic.getParent());
            Files.writeString(projectStatic, html, StandardCharsets.UTF_8);

            Path workingStatic = Path.of(userDir, "static", "1.6_saved.html");
            Files.createDirectories(workingStatic.getParent());
            Files.writeString(workingStatic, html, StandardCharsets.UTF_8);

            Path rootFile = Path.of(userDir, "1.6_saved.html");
            Files.writeString(rootFile, html, StandardCharsets.UTF_8);

            // notify subscribers
            for (SseEmitter e : emitters) {
                try {
                    e.send(SseEmitter.event().name("saved").data(java.time.Instant.now().toString()));
                } catch (Exception ex) {
                    emitters.remove(e);
                }
            }

            return ResponseEntity.ok().body(java.util.Map.of("ok", true, "paths", new String[]{projectStatic.toString(), workingStatic.toString(), rootFile.toString()}));
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(java.util.Map.of("ok", false, "message", ex.getMessage()));
        }
    }
}

package com.spoon.demo.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@RestController
public class AccountController1_1 {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    public void sendSimpleEmail(String to, String subject, String content) {
        if (mailSender == null) {
            // Mail sender not configured (e.g., local dev). Avoid NPE and log the attempt.
            System.out.println("Mail sender not configured. Skipping email to " + to + " (subject: " + subject + ")");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject(subject);
        message.setText(content);
        mailSender.send(message);
    }

    @PostMapping("/accounts/create")
    public ResponseEntity<?> createAccount(@RequestBody Map<String, String> body) {
        String acct = body.getOrDefault("account", "").trim();
        String pwd = body.getOrDefault("password", "");
        String email = body.getOrDefault("email", "").trim();
        String link = body.getOrDefault("link", "").trim();
        if (acct.isBlank() || pwd.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "account and password required"));

        try {
            String line = String.format("%s,%s\n", acct.replaceAll(",", ""), pwd.replaceAll(",", ""));
            String userDir = System.getProperty("user.dir");
            Path projectStatic = Path.of(userDir, "src", "main", "resources", "static", "accounts.csv");
            Files.createDirectories(projectStatic.getParent());
            Files.writeString(projectStatic, line, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            Path workingStatic = Path.of(userDir, "static", "accounts.csv");
            Files.createDirectories(workingStatic.getParent());
            Files.writeString(workingStatic, line, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            Path rootFile = Path.of(userDir, "accounts.csv");
            Files.writeString(rootFile, line, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

            // If an email was provided, attempt to send a confirmation (or create a fallback confirmation file)
            boolean emailSent = false;
            String confirmationPath = null;
            if (!email.isBlank()) {
                if (link.isBlank()) {
                    link = "http://localhost:8080/1.1.html";
                }

                if (mailSender != null) {
                    // Try to send a simple confirmation email
                    sendSimpleEmail(email, "Account confirmation", "Hello,\n\nPlease open the following link to confirm your account:\n" + link + "\n\n");
                    emailSent = true;
                } else {
                    // Fallback: write a confirmation HTML file into project static dir so developer can open it locally
                    String html = "<!doctype html><html><head><meta charset=\"utf-8\"><title>Confirmation</title></head><body>" +
                            "<p>This is a simulated confirmation email to " + email + "</p>" +
                            "<p>Please click <a href=\"" + link + "\">this link</a> to view the account page.</p>" +
                            "</body></html>";
                    Path out = Path.of(userDir, "static", "confirmation_" + email.replaceAll("[^a-zA-Z0-9@._-]", "_") + ".html");
                    Files.createDirectories(out.getParent());
                    Files.writeString(out, html, StandardCharsets.UTF_8);
                    confirmationPath = out.toString();
                }
            }

            return ResponseEntity.ok(Map.of("ok", true, "emailSent", emailSent, "confirmationPath", confirmationPath));
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/accounts/sendConfirmation")
    public ResponseEntity<?> sendConfirmation(@RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim();
        String link = body.getOrDefault("link", "").trim();
        if (email.isBlank() || link.isBlank()) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "email and link required"));
        try {
            // try to send email via JavaMailSender if available
            if (mailSender != null) {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setTo(email);
                msg.setSubject("Account confirmation");
                msg.setText("Hello,\n\nPlease open the following link to confirm your account:\n" + link + "\n\n(If this is a local dev environment, use MailHog or your SMTP settings.)");
                mailSender.send(msg);
                return ResponseEntity.ok(Map.of("ok", true, "sent", true));
            }

            // fallback: write a confirmation HTML file into project static dir
            String html = "<!doctype html><html><head><meta charset=\"utf-8\"><title>Confirmation</title></head><body>" +
                    "<p>This is a simulated confirmation email to " + email + "</p>" +
                    "<p>Please click <a href=\"" + link + "\">this link</a> to view the account page.</p>" +
                    "</body></html>";
            String userDir = System.getProperty("user.dir");
            Path out = Path.of(userDir, "static", "confirmation_" + email.replaceAll("[^a-zA-Z0-9@._-]", "_") + ".html");
            Files.createDirectories(out.getParent());
            Files.writeString(out, html, StandardCharsets.UTF_8);
            return ResponseEntity.ok(Map.of("ok", true, "path", out.toString()));
        } catch (Exception ex) {
            ex.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }
}

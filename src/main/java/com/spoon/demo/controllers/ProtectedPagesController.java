package com.spoon.demo.controllers;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Controller
public class ProtectedPagesController {

    @GetMapping("/2.2.html")
    public Object protected22(HttpSession session) {
        Object acct = session.getAttribute("account");
        if (acct == null) {
            return "redirect:/login.html";
        }

        try {
            InputStream is = Thread.currentThread().getContextClassLoader().getResourceAsStream("static/2.2.html");
            if (is == null) return "redirect:/login.html";
            byte[] bytes = is.readAllBytes();
            String html = new String(bytes, StandardCharsets.UTF_8);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.TEXT_HTML);
            return ResponseEntity.ok().headers(headers).body(html);
        } catch (Exception e) {
            return "redirect:/login.html";
        }
    }
}

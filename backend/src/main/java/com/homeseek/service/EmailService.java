package com.homeseek.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends notification emails (SRS FR-055 to FR-058) through the same Gmail SMTP account as password reset. Mocked in tests. */
@Component
public class EmailService {

    private final JavaMailSender sender;
    private final String username;
    private final String appPassword;

    public EmailService(JavaMailSender sender, @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String appPassword) {
        this.sender = sender;
        this.username = username;
        this.appPassword = appPassword;
    }

    public boolean configured() {
        return !username.isBlank() && !appPassword.isBlank();
    }

    /** Throws on failure; the caller records SENT or FAILED. */
    public void send(String to, String subject, String text) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom("HomeSeek <" + username + ">");
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        sender.send(m);
    }
}

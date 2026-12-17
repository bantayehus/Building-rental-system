package com.rentease.notification;

import com.rentease.setting.PlatformSettingsService;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Properties;

/** Sends email through the SMTP server configured in the platform settings (e.g. Gmail). */
@Component
public class EmailSender {

    private final PlatformSettingsService settings;

    public EmailSender(PlatformSettingsService settings) {
        this.settings = settings;
    }

    public boolean enabled() {
        return settings.getBool("mail.enabled", false) && !settings.get("mail.host", "").isBlank();
    }

    public void send(String to, String subject, String body) throws Exception {
        JavaMailSenderImpl mail = new JavaMailSenderImpl();
        mail.setHost(settings.get("mail.host", ""));
        mail.setPort(settings.getInt("mail.port", 587));
        String user = settings.get("mail.username", "");
        if (!user.isBlank()) {
            mail.setUsername(user);
            mail.setPassword(settings.get("mail.password", ""));
        }
        Properties p = mail.getJavaMailProperties();
        p.put("mail.smtp.auth", String.valueOf(!user.isBlank()));
        p.put("mail.smtp.starttls.enable", String.valueOf(settings.getBool("mail.starttls", true)));
        p.put("mail.smtp.connectiontimeout", "10000");
        p.put("mail.smtp.timeout", "15000");
        p.put("mail.smtp.writetimeout", "15000");
        MimeMessage msg = mail.createMimeMessage();
        MimeMessageHelper h = new MimeMessageHelper(msg, false, "UTF-8");
        String from = settings.get("mail.from", "");
        h.setFrom(from.isBlank() ? (user.isBlank() ? "no-reply@localhost" : user) : from, settings.get(PlatformSettingsService.SYSTEM_NAME, "RentEase"));
        h.setTo(to);
        h.setSubject(subject == null ? "" : subject);
        h.setText(body, false);
        mail.send(msg);
    }
}

package com.shelfwise.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private final WebClient.Builder webClientBuilder;

    @Value("${shelfwise.mail.resend-api-key:}")
    private String resendApiKey;

    @Value("${shelfwise.mail.from:onboarding@resend.dev}")
    private String mailFrom;

    @Value("${shelfwise.app.base-url:http://localhost:5173}")
    private String appBaseUrl;

    public void sendVerificationEmail(String toEmail, String fullName, String rawToken) {
        String base = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        String verifyUrl = base + "/?verify=" + rawToken;
        String subject = "Verify your ShelfWise ERP account";
        String html = """
                <div style="font-family:Inter,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;background:#0f1629;color:#f1f5f9;border-radius:12px;">
                  <h2 style="margin-top:0;color:#818cf8;">Welcome to ShelfWise ERP</h2>
                  <p>Hi %s,</p>
                  <p>Please verify your email address to activate your account. This link expires in 24 hours.</p>
                  <p style="margin:24px 0;">
                    <a href="%s" style="background:#6366f1;color:#ffffff;padding:12px 22px;border-radius:8px;text-decoration:none;font-weight:600;">Verify Email Address</a>
                  </p>
                  <p style="font-size:12px;color:#94a3b8;">Or copy this link: %s</p>
                </div>
                """.formatted(escapeHtml(fullName), verifyUrl, verifyUrl);

        sendEmail(toEmail, subject, html, verifyUrl);
    }

    public void sendPasswordResetEmail(String toEmail, String fullName, String rawToken) {
        String base = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        String resetUrl = base + "/?reset=" + rawToken;
        String subject = "Reset your ShelfWise ERP password";
        String html = """
                <div style="font-family:Inter,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;background:#0f1629;color:#f1f5f9;border-radius:12px;">
                  <h2 style="margin-top:0;color:#818cf8;">Password Reset Request</h2>
                  <p>Hi %s,</p>
                  <p>We received a request to reset your ShelfWise ERP password. This link expires in 1 hour.</p>
                  <p style="margin:24px 0;">
                    <a href="%s" style="background:#6366f1;color:#ffffff;padding:12px 22px;border-radius:8px;text-decoration:none;font-weight:600;">Reset Password</a>
                  </p>
                  <p style="font-size:12px;color:#94a3b8;">If you didn't request this, you can safely ignore this email.</p>
                </div>
                """.formatted(escapeHtml(fullName), resetUrl);

        sendEmail(toEmail, subject, html, resetUrl);
    }

    private void sendEmail(String toEmail, String subject, String html, String actionUrl) {
        if (resendApiKey == null || resendApiKey.isBlank()) {
            log.info("[DEV EMAIL] RESEND_API_KEY not set. To: {} | Subject: {} | Link: {}",
                    toEmail, subject, actionUrl);
            return;
        }

        Map<String, Object> payload = Map.of(
                "from", mailFrom,
                "to", List.of(toEmail),
                "subject", subject,
                "html", html
        );

        try {
            webClientBuilder.build()
                    .post()
                    .uri(RESEND_API_URL)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + resendApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .timeout(Duration.ofSeconds(10))
                    .block();
            log.info("Sent email '{}' to {}", subject, toEmail);
        } catch (Exception ex) {
            log.error("Failed to send email '{}' to {}: {}", subject, toEmail, ex.getMessage());
            throw new RuntimeException("Unable to send email at this time");
        }
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

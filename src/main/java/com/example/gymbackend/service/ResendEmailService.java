package com.example.gymbackend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class ResendEmailService {

    private static final String RESEND_ENDPOINT = "https://api.resend.com/emails";

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${mail.resend.api-key:}")
    private String resendApiKey;

    @Value("${mail.from:Friends Fitness <onboarding@resend.dev>}")
    private String defaultFrom;

    @Value("${mail.cash-report.recipients:}")
    private String defaultRecipients;

    public List<String> resolveRecipients(String overrideRecipients) {
        String raw = (overrideRecipients != null && !overrideRecipients.isBlank())
                ? overrideRecipients
                : defaultRecipients;
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split("[,;\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && s.contains("@"))
                .distinct()
                .collect(Collectors.toList());
    }

    public boolean isConfigured() {
        return resendApiKey != null && !resendApiKey.isBlank();
    }

    public String sendHtmlEmail(List<String> recipients, String subject, String htmlBody) {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "RESEND_API_KEY no está configurada en las variables de entorno del servidor.");
        }
        if (recipients == null || recipients.isEmpty()) {
            throw new IllegalArgumentException(
                    "No hay correos destinatarios configurados (CASH_REPORT_RECIPIENTS o correo manual).");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(resendApiKey.trim());

        Map<String, Object> body = new HashMap<>();
        body.put("from", defaultFrom);
        body.put("to", recipients);
        body.put("subject", subject);
        body.put("html", htmlBody);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                    RESEND_ENDPOINT, HttpMethod.POST, entity, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Object id = response.getBody().get("id");
                return id != null ? id.toString() : "sent";
            }
            throw new IllegalStateException("Resend respondió con estado HTTP " + response.getStatusCode());
        } catch (HttpStatusCodeException ex) {
            throw new IllegalStateException(
                    "Error al enviar correo con Resend (HTTP " + ex.getStatusCode().value() + "): " + ex.getResponseBodyAsString());
        }
    }
}

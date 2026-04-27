package com.banking.mail.service;

import com.banking.mail.config.MailProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "brevo")
public class BrevoMailDeliveryClient implements MailDeliveryClient {

    private final HttpClient mailHttpClient;
    private final ObjectMapper objectMapper;
    private final MailProperties mailProperties;

    @Override
    public void send(MailMessage message) {
        validateConfiguration();

        try {
            URI uri = URI.create(normalizeBaseUrl(mailProperties.getBrevo().getBaseUrl()) + "/v3/smtp/email");
            String requestBody = objectMapper.writeValueAsString(Map.of(
                    "sender", Map.of(
                            "email", mailProperties.getFrom(),
                            "name", mailProperties.getFromName()
                    ),
                    "to", List.of(Map.of("email", message.to())),
                    "subject", message.subject(),
                    "htmlContent", message.htmlBody()
            ));

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(20))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", mailProperties.getBrevo().getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = mailHttpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Brevo API returned status " + response.statusCode() + " with body: " + response.body());
            }

            String messageId = extractMessageId(response.body());
            log.info("Email sent via Brevo to={} subject={} messageId={}", message.to(), message.subject(), messageId);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to send Brevo email to " + message.to() + ": " + ex.getMessage(), ex);
        }
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(mailProperties.getBrevo().getApiKey())) {
            throw new IllegalStateException("Brevo provider requires app.mail.brevo.api-key");
        }
        if (!StringUtils.hasText(mailProperties.getFrom())) {
            throw new IllegalStateException("Mail sender address is required");
        }
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return "https://api.brevo.com";
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String extractMessageId(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return "n/a";
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            return root.path("messageId").asText("n/a");
        } catch (Exception ex) {
            log.debug("Unable to parse Brevo response body for messageId: {}", responseBody, ex);
            return "n/a";
        }
    }
}


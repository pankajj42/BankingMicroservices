package com.banking.mail.service;

import com.banking.mail.config.MailProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BrevoMailDeliveryClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer httpServer;
    private AtomicReference<String> requestBody;
    private AtomicReference<String> apiKeyHeader;
    private AtomicReference<String> requestPath;

    @BeforeEach
    void setUp() throws IOException {
        requestBody = new AtomicReference<>();
        apiKeyHeader = new AtomicReference<>();
        requestPath = new AtomicReference<>();

        httpServer = HttpServer.create(new InetSocketAddress(0), 0);
        httpServer.createContext("/v3/smtp/email", this::handleRequest);
        httpServer.start();
    }

    @AfterEach
    void tearDown() {
        if (httpServer != null) {
            httpServer.stop(0);
        }
    }

    @Test
    void send_postsTransactionalEmailRequest() throws Exception {
        BrevoMailDeliveryClient client = new BrevoMailDeliveryClient(
                HttpClient.newHttpClient(),
                objectMapper,
                mailProperties("http://localhost:" + httpServer.getAddress().getPort(), "test-brevo-key")
        );

        client.send(new MailMessage("user@example.com", "Subject", "<html>Hello</html>"));

        JsonNode payload = objectMapper.readTree(requestBody.get());
        assertEquals("/v3/smtp/email", requestPath.get());
        assertEquals("test-brevo-key", apiKeyHeader.get());
        assertEquals("no-reply@test.local", payload.path("sender").path("email").asText());
        assertEquals("Banking App", payload.path("sender").path("name").asText());
        assertEquals("user@example.com", payload.path("to").get(0).path("email").asText());
        assertEquals("Subject", payload.path("subject").asText());
        assertEquals("<html>Hello</html>", payload.path("htmlContent").asText());
    }

    @Test
    void send_throwsWhenApiKeyMissing() {
        BrevoMailDeliveryClient client = new BrevoMailDeliveryClient(
                HttpClient.newHttpClient(),
                objectMapper,
                mailProperties("http://localhost:" + httpServer.getAddress().getPort(), "")
        );

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> client.send(new MailMessage("user@example.com", "Subject", "<html>Hello</html>")));

        assertEquals("Brevo provider requires app.mail.brevo.api-key", exception.getMessage());
    }

    private MailProperties mailProperties(String baseUrl, String apiKey) {
        MailProperties properties = new MailProperties();
        properties.setProvider(MailProperties.Provider.BREVO);
        properties.setFrom("no-reply@test.local");
        properties.setFromName("Banking App");
        properties.getBrevo().setBaseUrl(baseUrl);
        properties.getBrevo().setApiKey(apiKey);
        return properties;
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        requestPath.set(exchange.getRequestURI().getPath());
        apiKeyHeader.set(exchange.getRequestHeaders().getFirst("api-key"));
        requestBody.set(readRequestBody(exchange.getRequestBody()));
        byte[] response = "{\"messageId\":\"brevo-message-id\"}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(201, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

    private String readRequestBody(InputStream inputStream) throws IOException {
        return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
    }
}


package com.banking.mail.integration;

import com.banking.common.event.OtpMailEvent;
import com.banking.common.event.TransactionNotificationEvent;
import com.banking.mail.MailServiceApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = MailServiceApplication.class)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class MailDeliveryIntegrationTest {

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.8.0"));

    @Container
    static final GenericContainer<?> MAILHOG =
            new GenericContainer<>(DockerImageName.parse("mailhog/mailhog:v1.0.1"))
                    .withExposedPorts(1025, 8025);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    static void createTopics() throws Exception {
        try (AdminClient adminClient = AdminClient.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()
        ))) {
            adminClient.createTopics(List.of(
                    new NewTopic("mail.otp", 1, (short) 1),
                    new NewTopic("mail.otp.DLT", 1, (short) 1),
                    new NewTopic("mail.transaction-notification", 1, (short) 1),
                    new NewTopic("mail.transaction-notification.DLT", 1, (short) 1)
            )).all().get();
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
        registry.add("spring.mail.host", MAILHOG::getHost);
        registry.add("spring.mail.port", () -> MAILHOG.getMappedPort(1025));
        registry.add("MAIL_HOST", MAILHOG::getHost);
        registry.add("MAIL_PORT", () -> MAILHOG.getMappedPort(1025));
        registry.add("MAIL_FROM", () -> "no-reply@integration.test");
    }

    @Test
    void otpMailEvent_isDeliveredToMailhog() throws Exception {
        String recipient = "otp-" + UUID.randomUUID() + "@example.com";

        OtpMailEvent event = OtpMailEvent.builder()
                .userId(UUID.randomUUID().toString())
                .email(recipient)
                .emailType("OTP_LOGIN")
                .otpCode("123456")
                .expiresAt(Instant.now().plusSeconds(600))
                .build();

        send("mail.otp", event.getUserId(), event);

        JsonNode message = awaitMessage(recipient, "Your Banking OTP", "123456");
        assertNotNull(message);
    }

    @Test
    void transactionNotificationEvent_isDeliveredToMailhog() throws Exception {
        String recipient = "txn-" + UUID.randomUUID() + "@example.com";

        TransactionNotificationEvent event = TransactionNotificationEvent.builder()
                .userId(UUID.randomUUID().toString())
                .email(recipient)
                .transactionId("txn-123")
                .type("DEPOSIT")
                .amount("250.00")
                .currency("INR")
                .status("COMPLETED")
                .timestamp(Instant.now())
                .build();

        send("mail.transaction-notification", event.getUserId(), event);

        JsonNode message = awaitMessage(recipient, "Transaction update", "txn-123");
        assertNotNull(message);
    }

    private void send(String topic, String key, Object payload) {
        Map<String, Object> props = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class,
                JsonSerializer.ADD_TYPE_INFO_HEADERS, false
        );

        DefaultKafkaProducerFactory<String, Object> producerFactory = new DefaultKafkaProducerFactory<>(props);
        KafkaTemplate<String, Object> kafkaTemplate = new KafkaTemplate<>(producerFactory);
        try {
            kafkaTemplate.send(topic, key, payload).get();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to publish test message to topic " + topic, ex);
        } finally {
            kafkaTemplate.destroy();
            producerFactory.destroy();
        }
    }

    private JsonNode awaitMessage(String recipient, String subject, String bodyContains) throws Exception {
        String lastResponse = "";
        URI uri = URI.create("http://" + MAILHOG.getHost() + ":" + MAILHOG.getMappedPort(8025) + "/api/v2/messages");

        for (int attempt = 0; attempt < 30; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            lastResponse = response.body();

            JsonNode items = OBJECT_MAPPER.readTree(lastResponse).path("items");
            for (JsonNode item : items) {
                String to = extractFirst(item.path("Content").path("Headers").path("To"));
                String msgSubject = extractFirst(item.path("Content").path("Headers").path("Subject"));
                String body = item.path("Content").path("Body").asText("");

                if (to.contains(recipient) && subject.equals(msgSubject) && body.contains(bodyContains)) {
                    return item;
                }
            }

            Thread.sleep(1000);
        }

        fail("Timed out waiting for MailHog message to=" + recipient + " subject=" + subject + ". Last response: " + lastResponse);
        return null;
    }

    private String extractFirst(JsonNode node) {
        if (node.isArray() && !node.isEmpty()) {
            return node.get(0).asText("");
        }
        return node.asText("");
    }
}


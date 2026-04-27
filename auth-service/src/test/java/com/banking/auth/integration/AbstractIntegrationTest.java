package com.banking.auth.integration;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class AbstractIntegrationTest {

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("auth_db")
                    .withUsername("banking")
                    .withPassword("secret");

    @Container
    protected static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.8.0"));

    @Container
    protected static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static Path testPrivateKeyPath;
    private static Path testPublicKeyPath;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();

            Path dir = Files.createTempDirectory("auth-it-keys-");
            testPrivateKeyPath = dir.resolve("private.pem");
            testPublicKeyPath = dir.resolve("public.pem");

            String privatePem = toPem("PRIVATE KEY", keyPair.getPrivate().getEncoded());
            String publicPem = toPem("PUBLIC KEY", keyPair.getPublic().getEncoded());

            Files.writeString(testPrivateKeyPath, privatePem, StandardCharsets.UTF_8);
            Files.writeString(testPublicKeyPath, publicPem, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate integration-test RSA key pair", e);
        }
    }

    @BeforeAll
    static void createTopics() throws Exception {
        try (AdminClient adminClient = AdminClient.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()
        ))) {
            adminClient.createTopics(List.of(
                    new NewTopic("mail.otp", 1, (short) 1)
            )).all().get();
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        // Datasource
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        // Kafka + Redis
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));

        // App-level placeholders used by application.yml
        registry.add("AUTH_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("POSTGRES_USER", POSTGRES::getUsername);
        registry.add("POSTGRES_PASSWORD", POSTGRES::getPassword);
        registry.add("REDIS_HOST", REDIS::getHost);
        registry.add("REDIS_PORT", () -> REDIS.getMappedPort(6379));
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);

        // JWT key files (generated at runtime)
        registry.add("JWT_RSA_PRIVATE_KEY_PATH", () -> testPrivateKeyPath.toString());
        registry.add("JWT_RSA_PUBLIC_KEY_PATH", () -> testPublicKeyPath.toString());

        // OAuth placeholders
        registry.add("GOOGLE_CLIENT_ID", () -> "dummy-google-client-id");
        registry.add("GOOGLE_CLIENT_SECRET", () -> "dummy-google-client-secret");

        // Service URLs used by the app
        registry.add("APP_BASE_URL", () -> "http://localhost:8081");
        registry.add("FRONTEND_URL", () -> "http://localhost:3000");
        registry.add("ACCOUNT_SERVICE_URL", () -> "http://localhost:65535");
        registry.add("INTERNAL_SECRET", () -> "test-internal-secret");
    }

    private static String toPem(String type, byte[] content) {
        String base64 = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(content);
        return "-----BEGIN " + type + "-----\n"
                + base64
                + "\n-----END " + type + "-----\n";
    }
}

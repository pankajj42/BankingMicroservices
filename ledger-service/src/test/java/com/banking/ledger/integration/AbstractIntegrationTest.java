package com.banking.ledger.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("ledger_db")
            .withUsername("banking")
            .withPassword("secret");

    protected static final WireMockServer ACCOUNT_MOCK = new WireMockServer(0);
    protected static final WireMockServer MOCK_SERVICE = new WireMockServer(0);

    static {
        ACCOUNT_MOCK.start();
        MOCK_SERVICE.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("LEDGER_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("POSTGRES_USER", POSTGRES::getUsername);
        registry.add("POSTGRES_PASSWORD", POSTGRES::getPassword);

        registry.add("app.account-service.url", ACCOUNT_MOCK::baseUrl);
        registry.add("app.mock-service.url", MOCK_SERVICE::baseUrl);
        registry.add("app.internal-secret", () -> "test-internal-secret");

        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> "http://localhost:9999/.well-known/jwks.json");
    }
}


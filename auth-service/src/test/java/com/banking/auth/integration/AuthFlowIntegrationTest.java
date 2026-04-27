package com.banking.auth.integration;

import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.common.event.OtpMailEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Test
    void signup_verifyEmail_otpLogin_logout_accessTokenOnlyFlow() throws Exception {
        String email = "integration.user@example.com";

        // 1) Signup
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "integration.user@example.com",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isCreated());

        // 2) Verify email using token from DB
        List<EmailVerificationToken> tokens = tokenRepository.findAll();
        assertThat(tokens).hasSize(1);

        String verificationToken = tokens.get(0).getToken();
        mockMvc.perform(get("/auth/verify-email").param("token", verificationToken))
                .andExpect(status().isOk());

        // 3) Initiate OTP login
        mockMvc.perform(post("/auth/login/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "integration.user@example.com"
                                }
                                """))
                .andExpect(status().isOk());

        // 4) Consume OTP from Kafka event mail.otp
        String otp = waitForOtpLoginEvent(email)
                .map(OtpMailEvent::getOtpCode)
                .orElseThrow(() -> new AssertionError("OTP_LOGIN event not produced"));

        // 5) Verify OTP and receive JWT
        var loginResult = mockMvc.perform(post("/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "integration.user@example.com",
                                  "otpCode": "%s"
                                }
                                """.formatted(otp)))
                .andExpect(status().isOk())
                .andReturn();

        String response = loginResult.getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(response);
        String accessToken = json.path("data").path("accessToken").asText();
        String tokenType = json.path("data").path("tokenType").asText();
        long expiresIn = json.path("data").path("expiresIn").asLong();
        assertThat(accessToken).isNotBlank();
        assertThat(tokenType).isEqualTo("Bearer");
        assertThat(expiresIn).isPositive();
        assertThat(json.path("data").path("refreshToken").isMissingNode()).isTrue();
        assertThat(json.path("data").path("refreshExpiresIn").isMissingNode()).isTrue();

        // 6) Logout is stateless and should succeed without refresh token/cookie.
        mockMvc.perform(post("/auth/logout"))
                .andExpect(status().isOk());

        // 7) Login still works after logout (client receives a fresh access token).
        mockMvc.perform(post("/auth/login/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "integration.user@example.com"
                                }
                                """))
                .andExpect(status().isOk());

        var reLoginResult = mockMvc.perform(post("/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "integration.user@example.com",
                                  "otpCode": "%s"
                                }
                                """.formatted(waitForOtpLoginEvent(email)
                                        .map(OtpMailEvent::getOtpCode)
                                        .orElseThrow(() -> new AssertionError("OTP_LOGIN event not produced for relogin")))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode reloginJson = objectMapper.readTree(reLoginResult.getResponse().getContentAsString());
        assertThat(reloginJson.path("data").path("accessToken").asText()).isNotBlank();
        assertThat(reLoginResult.getResponse().getHeaders("Set-Cookie")).isEmpty();
    }

    private Optional<OtpMailEvent> waitForOtpLoginEvent(String email) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "auth-flow-it");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class.getName());
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "*");
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE, OtpMailEvent.class.getName());
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, false);

        try (KafkaConsumer<String, OtpMailEvent> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of("mail.otp"));
            long deadline = System.currentTimeMillis() + 15_000;

            while (System.currentTimeMillis() < deadline) {
                ConsumerRecords<String, OtpMailEvent> records = consumer.poll(Duration.ofMillis(500));
                for (ConsumerRecord<String, OtpMailEvent> record : records) {
                    OtpMailEvent event = record.value();
                    if (event != null
                            && "OTP_LOGIN".equals(event.getEmailType())
                            && email.equals(event.getEmail())) {
                        return Optional.of(event);
                    }
                }
            }
            return Optional.empty();
        }
    }
}


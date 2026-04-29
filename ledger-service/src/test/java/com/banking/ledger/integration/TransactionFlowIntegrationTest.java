package com.banking.ledger.integration;

import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
class TransactionFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository transactionRepository;

    private UUID userId;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        ACCOUNT_MOCK.resetAll();

        ACCOUNT_MOCK.stubFor(get(urlMatching("/internal/accounts/user/.*"))
                .withHeader("X-Internal-Secret", equalTo("test-internal-secret"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"success":true,"message":"Account fetched","data":{
                                  "id":"%s",
                                  "userId":"%s",
                                  "availableBalance":1000.00,
                                  "heldBalance":0.00,
                                  "currency":"INR",
                                  "status":"ACTIVE",
                                  "version":0
                                }}
                                """.formatted(accountId, userId))));

        ACCOUNT_MOCK.stubFor(WireMock.post(urlMatching("/internal/accounts/.*/debit"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"success":true,"message":"Account debited","data":{
                                  "id":"%s",
                                  "userId":"%s",
                                  "availableBalance":900.00,
                                  "heldBalance":0.00,
                                  "currency":"INR",
                                  "status":"ACTIVE",
                                  "version":1
                                }}
                                """.formatted(accountId, userId))));

        ACCOUNT_MOCK.stubFor(WireMock.post(urlPathEqualTo("/internal/accounts/transfer"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"success":true,"message":"Transfer completed","data":{
                                  "fromAccount":{"id":"%s","userId":"%s","availableBalance":800.00,"heldBalance":0.00,"currency":"INR","status":"ACTIVE","version":1},
                                  "toAccount":{"id":"%s","userId":"%s","availableBalance":1200.00,"heldBalance":0.00,"currency":"INR","status":"ACTIVE","version":1}
                                }}
                                """.formatted(accountId, userId, UUID.randomUUID(), UUID.randomUUID()))));
    }

    @Test
    void withdrawFlow_completesTransaction() throws Exception {
        String body = """
                {
                  "type":"WITHDRAW",
                  "amount":100.00,
                  "currency":"INR",
                  "description":"ATM cash"
                }
                """;

        mockMvc.perform(post("/transactions")
                        .header("X-User-Id", userId)
                        .header("Idempotency-Key", "idem-wd-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        Transaction transaction = transactionRepository.findByIdempotencyKey("idem-wd-1").orElseThrow();
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void internalTransferFlow_completesTransaction() throws Exception {
        UUID target = UUID.randomUUID();
        String body = """
                {
                  "type":"TRANSFER_INTERNAL",
                  "amount":50.00,
                  "currency":"INR",
                  "description":"Wallet move",
                  "targetAccountId":"%s"
                }
                """.formatted(target);

        mockMvc.perform(post("/transactions")
                        .header("X-User-Id", userId)
                        .header("Idempotency-Key", "idem-tr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        Transaction transaction = transactionRepository.findByIdempotencyKey("idem-tr-1").orElseThrow();
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void duplicateIdempotencyKey_returnsSameResponseWithHttp200() throws Exception {
        String body = """
                {
                  "type":"WITHDRAW",
                  "amount":10.00,
                  "currency":"INR"
                }
                """;

        mockMvc.perform(post("/transactions")
                        .header("X-User-Id", userId)
                        .header("Idempotency-Key", "idem-dup-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/transactions")
                        .header("X-User-Id", userId)
                        .header("Idempotency-Key", "idem-dup-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        assertThat(transactionRepository.findAll().stream()
                .filter(tx -> "idem-dup-1".equals(tx.getIdempotencyKey()))
                .count()).isEqualTo(1);

        ACCOUNT_MOCK.verify(1, WireMock.postRequestedFor(urlMatching("/internal/accounts/.*/debit")));
    }
}


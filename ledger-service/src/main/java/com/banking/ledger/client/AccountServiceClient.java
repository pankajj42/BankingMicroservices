package com.banking.ledger.client;

import com.banking.common.dto.ApiResponse;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.client.dto.AmountRequest;
import com.banking.ledger.client.dto.TransferRequest;
import com.banking.ledger.client.dto.TransferResponseDto;
import com.banking.ledger.exception.DownstreamServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AccountServiceClient {

    private static final ParameterizedTypeReference<ApiResponse<AccountDto>> ACCOUNT_RESPONSE =
            new ParameterizedTypeReference<>() {};

    private static final ParameterizedTypeReference<ApiResponse<TransferResponseDto>> TRANSFER_RESPONSE =
            new ParameterizedTypeReference<>() {};

    private final RestClient accountServiceRestClient;

    public AccountDto getAccountByUserId(UUID userId, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.get()
                .uri("/internal/accounts/user/{userId}", userId)
                .header("X-Internal-Secret", internalSecret)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Failed to load account for user " + userId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public AccountDto debit(UUID accountId, BigDecimal amount, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/{id}/debit", accountId)
                .header("X-Internal-Secret", internalSecret)
                .body(new AmountRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Account debit failed for account " + accountId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public AccountDto credit(UUID accountId, BigDecimal amount, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/{id}/credit", accountId)
                .header("X-Internal-Secret", internalSecret)
                .body(new AmountRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Account credit failed for account " + accountId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public AccountDto reserve(UUID accountId, BigDecimal amount, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/{id}/reserve", accountId)
                .header("X-Internal-Secret", internalSecret)
                .body(new AmountRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Account reserve failed for account " + accountId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public AccountDto releaseHold(UUID accountId, BigDecimal amount, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/{id}/release-hold", accountId)
                .header("X-Internal-Secret", internalSecret)
                .body(new AmountRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Release hold failed for account " + accountId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public AccountDto finalizeHold(UUID accountId, BigDecimal amount, String internalSecret) {
        ApiResponse<AccountDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/{id}/finalize-hold", accountId)
                .header("X-Internal-Secret", internalSecret)
                .body(new AmountRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Finalize hold failed for account " + accountId);
                })
                .body(ACCOUNT_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }

    public TransferResponseDto transfer(UUID fromAccountId, UUID toAccountId, BigDecimal amount, String internalSecret) {
        ApiResponse<TransferResponseDto> response = accountServiceRestClient.post()
                .uri("/internal/accounts/transfer")
                .header("X-Internal-Secret", internalSecret)
                .body(new TransferRequest(fromAccountId, toAccountId, amount))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Internal transfer failed for from=" + fromAccountId + " to=" + toAccountId);
                })
                .body(TRANSFER_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid account-service response");
        }
        return response.getData();
    }
}

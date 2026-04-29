package com.banking.ledger.client;

import com.banking.common.dto.ApiResponse;
import com.banking.ledger.client.dto.CreatePaymentSessionRequestDto;
import com.banking.ledger.client.dto.CreatePaymentSessionResponseDto;
import com.banking.ledger.client.dto.InitiateTransferRequestDto;
import com.banking.ledger.client.dto.MockTransferInitiationResponseDto;
import com.banking.ledger.exception.DownstreamServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class MockServiceClient {

    private static final ParameterizedTypeReference<ApiResponse<CreatePaymentSessionResponseDto>> SESSION_RESPONSE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<ApiResponse<MockTransferInitiationResponseDto>> TRANSFER_RESPONSE =
            new ParameterizedTypeReference<>() {};

    private final RestClient mockServiceRestClient;

    public CreatePaymentSessionResponseDto createPaymentSession(BigDecimal amount, String currency, String returnUrl) {
        ApiResponse<CreatePaymentSessionResponseDto> response = mockServiceRestClient.post()
                .uri("/mock/payment/create-session")
                .body(new CreatePaymentSessionRequestDto(amount, currency, returnUrl))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Failed to create payment session");
                })
                .body(SESSION_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid mock-service response");
        }
        return response.getData();
    }

    public MockTransferInitiationResponseDto initiateTransfer(
            String fromAccountRef,
            String toAccountRef,
            BigDecimal amount,
            String currency,
            String callbackUrl
    ) {
        ApiResponse<MockTransferInitiationResponseDto> response = mockServiceRestClient.post()
                .uri("/mock/bank/transfer/initiate")
                .body(new InitiateTransferRequestDto(fromAccountRef, toAccountRef, amount, currency, callbackUrl, null))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, clientResponse) -> {
                    throw new DownstreamServiceException(clientResponse.getStatusCode(),
                            "Failed to initiate external transfer");
                })
                .body(TRANSFER_RESPONSE);

        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new DownstreamServiceException(HttpStatusCode.valueOf(502), "Invalid mock-service response");
        }
        return response.getData();
    }
}

package com.banking.ledger.controller;

import com.banking.common.dto.ApiResponse;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.request.CreateTransactionRequest;
import com.banking.ledger.dto.response.TransactionResponse;
import com.banking.ledger.dto.response.TransactionStatusResponse;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping
    public ResponseEntity<ApiResponse<TransactionResponse>> create(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTransactionRequest request
    ) {
        TransactionService.CreateResult result = transactionService.create(userId, userEmail, idempotencyKey, request);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(ApiResponse.ok("Transaction processed", TransactionResponse.from(result.transaction())));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<TransactionResponse>>> list(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<TransactionResponse> payload = transactionService.list(userId, type, status, pageRequest)
                .map(TransactionResponse::from);
        return ResponseEntity.ok(ApiResponse.ok("Transactions fetched", payload));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TransactionResponse>> getById(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id
    ) {
        Transaction transaction = transactionService.getById(userId, id);
        return ResponseEntity.ok(ApiResponse.ok("Transaction fetched", TransactionResponse.from(transaction)));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<ApiResponse<TransactionStatusResponse>> status(
            @RequestHeader("X-User-Id") UUID userId,
            @PathVariable UUID id
    ) {
        Transaction transaction = transactionService.getById(userId, id);
        TransactionStatusResponse payload = new TransactionStatusResponse(transaction.getId(), transaction.getStatus().name());
        return ResponseEntity.ok(ApiResponse.ok("Transaction status fetched", payload));
    }
}

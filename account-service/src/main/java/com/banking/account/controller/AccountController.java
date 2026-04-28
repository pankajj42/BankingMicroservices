package com.banking.account.controller;

import com.banking.account.dto.request.AmountRequest;
import com.banking.account.dto.request.CreateAccountRequest;
import com.banking.account.dto.request.TransferRequest;
import com.banking.account.dto.response.AccountResponse;
import com.banking.account.dto.response.TransferResponse;
import com.banking.account.service.AccountService;
import com.banking.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/internal/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.createAccount(request.userId()));
        return ResponseEntity.ok(ApiResponse.ok("Account available", response));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<AccountResponse>> getByUserId(@PathVariable UUID userId) {
        AccountResponse response = AccountResponse.from(accountService.getByUserId(userId));
        return ResponseEntity.ok(ApiResponse.ok("Account fetched", response));
    }

    @PostMapping("/{id}/debit")
    public ResponseEntity<ApiResponse<AccountResponse>> debit(
            @PathVariable UUID id,
            @Valid @RequestBody AmountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.debit(id, request.amount()));
        return ResponseEntity.ok(ApiResponse.ok("Account debited", response));
    }

    @PostMapping("/{id}/credit")
    public ResponseEntity<ApiResponse<AccountResponse>> credit(
            @PathVariable UUID id,
            @Valid @RequestBody AmountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.credit(id, request.amount()));
        return ResponseEntity.ok(ApiResponse.ok("Account credited", response));
    }

    @PostMapping("/{id}/reserve")
    public ResponseEntity<ApiResponse<AccountResponse>> reserve(
            @PathVariable UUID id,
            @Valid @RequestBody AmountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.reserve(id, request.amount()));
        return ResponseEntity.ok(ApiResponse.ok("Funds reserved", response));
    }

    @PostMapping("/{id}/release-hold")
    public ResponseEntity<ApiResponse<AccountResponse>> releaseHold(
            @PathVariable UUID id,
            @Valid @RequestBody AmountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.releaseHold(id, request.amount()));
        return ResponseEntity.ok(ApiResponse.ok("Hold released", response));
    }

    @PostMapping("/{id}/finalize-hold")
    public ResponseEntity<ApiResponse<AccountResponse>> finalizeHold(
            @PathVariable UUID id,
            @Valid @RequestBody AmountRequest request) {
        AccountResponse response = AccountResponse.from(accountService.finalizeHold(id, request.amount()));
        return ResponseEntity.ok(ApiResponse.ok("Hold finalized", response));
    }

    @PostMapping("/transfer")
    public ResponseEntity<ApiResponse<TransferResponse>> transfer(@Valid @RequestBody TransferRequest request) {
        AccountService.TransferResult result = accountService.transfer(
                request.fromAccountId(),
                request.toAccountId(),
                request.amount());

        TransferResponse response = new TransferResponse(
                AccountResponse.from(result.fromAccount()),
                AccountResponse.from(result.toAccount())
        );
        return ResponseEntity.ok(ApiResponse.ok("Transfer completed", response));
    }
}


package com.banking.mock.controller;

import com.banking.common.dto.ApiResponse;
import com.banking.mock.dto.request.IncomingTransferRequest;
import com.banking.mock.dto.request.InitiateTransferRequest;
import com.banking.mock.dto.response.TransferInitiationResponse;
import com.banking.mock.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mock/bank/transfer")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping("/initiate")
    public ResponseEntity<ApiResponse<TransferInitiationResponse>> initiate(@Valid @RequestBody InitiateTransferRequest request) {
        TransferInitiationResponse response = transferService.initiateTransfer(request);
        return ResponseEntity.ok(ApiResponse.ok("Transfer simulation started", response));
    }

    @PostMapping("/incoming")
    public ResponseEntity<ApiResponse<Void>> incomingTransfer(@Valid @RequestBody IncomingTransferRequest request) {
        transferService.sendIncomingTransfer(request);
        return ResponseEntity.ok(ApiResponse.ok("Incoming transfer webhook sent", null));
    }
}


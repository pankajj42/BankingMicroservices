package com.banking.mock.controller;

import com.banking.common.dto.ApiResponse;
import com.banking.mock.dto.response.TransferSessionResponse;
import com.banking.mock.service.TransferApprovalService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/mock/bank/transfer")
public class TransferApprovalController {

    private final TransferApprovalService transferApprovalService;

    public TransferApprovalController(TransferApprovalService transferApprovalService) {
        this.transferApprovalService = transferApprovalService;
    }

    /** Returns all PENDING transfer sessions awaiting mock-bank operator decision. */
    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<List<TransferSessionResponse>>> listPending() {
        return ResponseEntity.ok(ApiResponse.ok("Pending transfers", transferApprovalService.listPending()));
    }

    /** Approves the transfer — fires TRANSFER_SUCCESS webhook to the gateway. */
    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<TransferSessionResponse>> approve(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Transfer approved", transferApprovalService.approve(id)));
    }

    /** Declines the transfer — fires TRANSFER_FAILURE webhook to the gateway. */
    @PostMapping("/{id}/decline")
    public ResponseEntity<ApiResponse<TransferSessionResponse>> decline(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok("Transfer declined", transferApprovalService.decline(id)));
    }
}


package com.banking.mock.controller;

import com.banking.common.dto.ApiResponse;
import com.banking.mock.dto.request.CreatePaymentSessionRequest;
import com.banking.mock.dto.response.CreatePaymentSessionResponse;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.PaymentSession;
import com.banking.mock.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Controller
@RequestMapping("/mock/payment")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/create-session")
    @ResponseBody
    public ResponseEntity<ApiResponse<CreatePaymentSessionResponse>> createSession(
            @Valid @RequestBody CreatePaymentSessionRequest request) {
        CreatePaymentSessionResponse response = paymentService.createSession(request);
        return ResponseEntity.ok(ApiResponse.ok("Payment session created", response));
    }

    @GetMapping("/{sessionId}")
    public String renderPaymentPage(@PathVariable UUID sessionId, Model model) {
        PaymentSession session = paymentService.getSession(sessionId);
        model.addAttribute("session", session);
        model.addAttribute("pending", session.getStatus() == MockSessionStatus.PENDING);
        return "payment";
    }

    @PostMapping("/{sessionId}/pay")
    public String pay(@PathVariable UUID sessionId) {
        String returnUrl = paymentService.completeSession(sessionId, MockSessionStatus.SUCCESS);
        return "redirect:" + returnUrl;
    }

    @PostMapping("/{sessionId}/cancel")
    public String cancel(@PathVariable UUID sessionId) {
        String returnUrl = paymentService.completeSession(sessionId, MockSessionStatus.FAILED);
        return "redirect:" + returnUrl;
    }
}


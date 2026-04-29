package com.banking.mock.controller;

import com.banking.common.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/mock")
public class CallbackController {

    private static final Logger log = LoggerFactory.getLogger(CallbackController.class);

    @PostMapping("/callback")
    public ResponseEntity<ApiResponse<Void>> receiveCallback(
            @RequestBody(required = false) String payload,
            @RequestHeader Map<String, String> headers) {
        log.info("Callback received headers={} payload={}", headers, payload);
        return ResponseEntity.ok(ApiResponse.ok("Callback received", null));
    }
}


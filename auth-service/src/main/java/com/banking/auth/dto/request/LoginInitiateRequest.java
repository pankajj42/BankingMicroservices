package com.banking.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginInitiateRequest(

        @Email(message = "Must be a valid email address")
        @NotBlank(message = "Email is required")
        String email
) {}


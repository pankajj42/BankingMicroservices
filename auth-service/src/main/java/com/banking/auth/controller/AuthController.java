package com.banking.auth.controller;

import com.banking.auth.dto.request.LoginInitiateRequest;
import com.banking.auth.dto.request.SignupRequest;
import com.banking.auth.dto.request.VerifyOtpRequest;
import com.banking.auth.dto.response.AuthTokenResponse;
import com.banking.auth.entity.User;
import com.banking.auth.repository.UserRepository;
import com.banking.auth.service.AuthService;
import com.banking.auth.service.EmailVerificationService;
import com.banking.auth.service.OtpService;
import com.banking.auth.service.TokenService;
import com.banking.common.dto.ApiResponse;
import com.banking.common.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final OtpService otpService;
    private final EmailVerificationService emailVerificationService;
    private final TokenService tokenService;
    private final UserRepository userRepository;

    /** Step 1 of registration: create account + send verification email */
    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<Void>> signup(@Valid @RequestBody SignupRequest request) {
        authService.signup(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created. Please check your email to verify your account.", null));
    }

    /** Step 2 of registration: confirm email via link */
    @GetMapping("/verify-email")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(@RequestParam String token) {
        emailVerificationService.verify(token);
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully. You can now log in.", null));
    }

    /** Step 1 of login: request OTP */
    @PostMapping("/login/initiate")
    public ResponseEntity<ApiResponse<Void>> loginInitiate(
            @Valid @RequestBody LoginInitiateRequest request) {
        otpService.generateAndSend(request.email());
        return ResponseEntity.ok(ApiResponse.ok("OTP sent to your email address.", null));
    }

    /** Step 2 of login: verify OTP and receive JWT */
    @PostMapping("/login/verify-otp")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> loginVerifyOtp(
            @Valid @RequestBody VerifyOtpRequest request) {
        otpService.verify(request.email(), request.otpCode());

        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        AuthTokenResponse tokenResponse = AuthTokenResponse.accessOnly(
                tokenService.issueAccessToken(user.getId(), user.getEmail()),
                tokenService.getAccessTokenTtlSeconds());

        return ResponseEntity.ok(
                ApiResponse.ok("Login successful", tokenResponse));
    }

    /** Stateless logout: the client discards its access token. */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout() {
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully", null));
    }

}


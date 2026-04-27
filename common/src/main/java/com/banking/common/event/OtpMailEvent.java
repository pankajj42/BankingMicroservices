package com.banking.common.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpMailEvent {

    private String userId;
    private String email;
    /** OTP_LOGIN | VERIFY_EMAIL */
    private String emailType;
    private String otpCode;
    private String verificationLink;
    private Instant expiresAt;
}

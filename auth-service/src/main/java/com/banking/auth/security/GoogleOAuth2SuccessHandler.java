package com.banking.auth.security;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.AuthProvider;
import com.banking.auth.entity.User;
import com.banking.auth.repository.UserRepository;
import com.banking.auth.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
@RequiredArgsConstructor
public class GoogleOAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final AccountServiceClient accountServiceClient;
    private final TokenService tokenService;
    private final AppProperties appProperties;

    @Override
    @Transactional
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {

        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();

        String email          = oauth2User.getAttribute("email");
        String providerSubId  = oauth2User.getName();                  // Google 'sub' claim
        Boolean emailVerified = oauth2User.getAttribute("email_verified");

        boolean isNewUser = !userRepository.existsByEmail(email);

        User user = userRepository.findByEmail(email)
                .map(existing -> {
                    // If a LOCAL user logs in with Google for the first time, link their account
                    if (existing.getAuthProvider() == AuthProvider.LOCAL) {
                        existing.setAuthProvider(AuthProvider.GOOGLE);
                        existing.setProviderSubjectId(providerSubId);
                        existing.setEmailVerified(true);
                        return userRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .email(email)
                            .emailVerified(Boolean.TRUE.equals(emailVerified))
                            .authProvider(AuthProvider.GOOGLE)
                            .providerSubjectId(providerSubId)
                            .build();
                    return userRepository.save(newUser);
                });

        // Provision account only for genuinely new users
        if (isNewUser) {
            accountServiceClient.createAccount(user.getId());
        }

        String accessToken = tokenService.issueAccessToken(user.getId(), user.getEmail());

        log.info("Google OAuth2 login successful for userId={} isNew={}", user.getId(), isNewUser);

        // Redirect frontend to the OAuth2 callback page with fresh tokens.
        String redirectUrl = appProperties.getFrontendUrl()
                + "/oauth2/callback?token="
                + URLEncoder.encode(accessToken, StandardCharsets.UTF_8)
                + "&tokenType=Bearer";
        response.sendRedirect(redirectUrl);
    }
}


package com.banking.auth.integration;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.entity.AuthProvider;
import com.banking.auth.entity.User;
import com.banking.auth.repository.UserRepository;
import com.banking.auth.security.GoogleOAuth2SuccessHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class GoogleOAuth2SuccessHandlerIntegrationTest extends AbstractIntegrationTest {

    @MockBean
    private AccountServiceClient accountServiceClient;

    @Autowired
    private GoogleOAuth2SuccessHandler successHandler;

    @Autowired
    private UserRepository userRepository;

    @Test
    void createsNewGoogleUser_andRedirectsWithAccessToken() throws Exception {
        String email = "new.google.user@example.com";

        DefaultOAuth2User oauth2User = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "sub", "google-sub-123",
                        "email", email,
                        "email_verified", true,
                        "name", "Google User"
                ),
                "sub"
        );

        OAuth2AuthenticationToken authentication =
                new OAuth2AuthenticationToken(oauth2User, oauth2User.getAuthorities(), "google");

        MockHttpServletResponse response = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        User user = userRepository.findByEmail(email).orElseThrow();
        assertThat(user.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getProviderSubjectId()).isEqualTo("google-sub-123");
        assertThat(user.isEmailVerified()).isTrue();

        String redirected = response.getRedirectedUrl();
        assertThat(redirected).isNotBlank();
        assertThat(redirected).contains("/oauth2/callback?token=");
        assertThat(redirected).doesNotContain("refreshToken=");
        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        verify(accountServiceClient).createAccount(user.getId());
    }

    @Test
    void linksExistingLocalUserToGoogleProvider() throws Exception {
        String email = "existing.local@example.com";

        User existing = User.builder()
                .email(email)
                .passwordHash("$2a$10$placeholder")
                .emailVerified(false)
                .authProvider(AuthProvider.LOCAL)
                .build();
        userRepository.save(existing);

        DefaultOAuth2User oauth2User = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "sub", "google-sub-999",
                        "email", email,
                        "email_verified", true,
                        "name", "Existing Local"
                ),
                "sub"
        );

        OAuth2AuthenticationToken authentication =
                new OAuth2AuthenticationToken(oauth2User, oauth2User.getAuthorities(), "google");

        MockHttpServletResponse response = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        User user = userRepository.findByEmail(email).orElseThrow();
        assertThat(user.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getProviderSubjectId()).isEqualTo("google-sub-999");
        assertThat(user.isEmailVerified()).isTrue();

        String redirected = response.getRedirectedUrl();
        assertThat(redirected).isNotBlank();
        assertThat(redirected).contains("/oauth2/callback?token=");
        assertThat(redirected).doesNotContain("refreshToken=");
        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        verifyNoInteractions(accountServiceClient);
    }
}


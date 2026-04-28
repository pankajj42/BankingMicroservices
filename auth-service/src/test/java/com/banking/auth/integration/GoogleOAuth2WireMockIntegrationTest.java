package com.banking.auth.integration;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.entity.AuthProvider;
import com.banking.auth.entity.User;
import com.banking.auth.repository.UserRepository;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class GoogleOAuth2WireMockIntegrationTest extends AbstractIntegrationTest {

    private static final WireMockServer WIREMOCK = new WireMockServer(options().dynamicPort());

    static {
        WIREMOCK.start();
    }

    @DynamicPropertySource
    static void overrideGoogleProvider(DynamicPropertyRegistry registry) {
        // Override Google OAuth endpoints to WireMock.
        registry.add("spring.security.oauth2.client.registration.google.client-id", () -> "test-google-client");
        registry.add("spring.security.oauth2.client.registration.google.client-secret", () -> "test-google-secret");
        registry.add("spring.security.oauth2.client.registration.google.scope", () -> "profile,email");

        registry.add("spring.security.oauth2.client.provider.google.authorization-uri",
                () -> WIREMOCK.baseUrl() + "/oauth2/authorize");
        registry.add("spring.security.oauth2.client.provider.google.token-uri",
                () -> WIREMOCK.baseUrl() + "/oauth2/token");
        registry.add("spring.security.oauth2.client.provider.google.user-info-uri",
                () -> WIREMOCK.baseUrl() + "/oauth2/userinfo");
        registry.add("spring.security.oauth2.client.provider.google.user-name-attribute", () -> "sub");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @MockBean
    private AccountServiceClient accountServiceClient;

    @BeforeEach
    void setUpStubs() {
        WIREMOCK.resetAll();

        WIREMOCK.stubFor(post(urlEqualTo("/oauth2/token"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "access_token":"google-access-token",
                                  "token_type":"Bearer",
                                  "expires_in":3600
                                }
                                """)));

        WIREMOCK.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo("/oauth2/userinfo"))
                .withHeader("Authorization", equalTo("Bearer google-access-token"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "sub":"google-sub-it-123",
                                  "email":"wiremock.google@example.com",
                                  "email_verified":true,
                                  "name":"WireMock User"
                                }
                                """)));
    }

    @AfterAll
    static void tearDown() {
        if (WIREMOCK.isRunning()) {
            WIREMOCK.stop();
        }
    }

    @Test
    void oauth2AuthorizationCodeCallback_createsOrUpdatesLocalUser_andIssuesPlatformJwt() throws Exception {
        // 1) Start OAuth2 flow to get valid state + session
        MvcResult startResult = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String authRedirectUrl = startResult.getResponse().getRedirectedUrl();
        assertThat(authRedirectUrl).isNotBlank();
        assertThat(authRedirectUrl).startsWith(WIREMOCK.baseUrl() + "/oauth2/authorize");

        MockHttpSession session = (MockHttpSession) startResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        String state = extractQueryParam(authRedirectUrl, "state");
        assertThat(state).isNotBlank();

        // 2) Simulate provider callback with the same state and a code
        MvcResult callbackResult = mockMvc.perform(get("/login/oauth2/code/google")
                        .param("code", "provider-code-123")
                        .param("state", state)
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String appRedirect = callbackResult.getResponse().getRedirectedUrl();
        assertThat(appRedirect).isNotBlank();
        assertThat(appRedirect).contains("/oauth2/callback?token=");
        assertThat(appRedirect).doesNotContain("refreshToken=");
        assertThat(callbackResult.getResponse().getHeaders("Set-Cookie")).isEmpty();

        // 3) Validate local user upsert happened
        User user = userRepository.findByEmail("wiremock.google@example.com").orElseThrow();
        assertThat(user.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getProviderSubjectId()).isEqualTo("google-sub-it-123");
        assertThat(user.isEmailVerified()).isTrue();
    }

    private String extractQueryParam(String url, String key) {
        String query = URI.create(url).getRawQuery();
        if (query == null || query.isBlank()) {
            return null;
        }
        Map<String, String> params = Arrays.stream(query.split("&"))
                .map(part -> part.split("=", 2))
                .collect(Collectors.toMap(
                        arr -> URLDecoder.decode(arr[0], StandardCharsets.UTF_8),
                        arr -> arr.length > 1 ? URLDecoder.decode(arr[1], StandardCharsets.UTF_8) : "",
                        (a, b) -> b
                ));
        return params.get(key);
    }
}

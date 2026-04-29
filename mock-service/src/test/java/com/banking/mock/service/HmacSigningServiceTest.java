package com.banking.mock.service;

import com.banking.mock.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HmacSigningServiceTest {

    @Test
    void shouldGenerateExpectedSha256HexSignature() {
        AppProperties appProperties = new AppProperties();
        appProperties.setWebhookHmacSecret("test-secret");

        HmacSigningService service = new HmacSigningService(appProperties);
        String signature = service.sign("{\"event\":\"ok\"}");

        assertThat(signature).isEqualTo("fc5c352dd63922110ca1d5c2f23289ed6e3a6369bd24b1747d2cd4ad7f083371");
    }
}


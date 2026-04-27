package com.banking.mail.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.mail")
public class MailProperties {

    private String from = "no-reply@banking.local";

    private String fromName = "Banking App";

    private Provider provider = Provider.SMTP;

    private Brevo brevo = new Brevo();

    public enum Provider {
        SMTP,
        BREVO
    }

    @Data
    public static class Brevo {

        private String baseUrl = "https://api.brevo.com";

        private String apiKey;
    }
}


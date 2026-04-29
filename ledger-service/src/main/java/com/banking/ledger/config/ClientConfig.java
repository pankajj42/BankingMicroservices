package com.banking.ledger.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

@Configuration
public class ClientConfig {

    @Bean
    public RestClient accountServiceRestClient(RestClient.Builder builder, AppProperties appProperties) {
        return builder
                .baseUrl(appProperties.getAccountService().getUrl())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                .build();
    }

    @Bean
    public RestClient mockServiceRestClient(RestClient.Builder builder, AppProperties appProperties) {
        return builder
                .baseUrl(appProperties.getMockService().getUrl())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                .build();
    }
}


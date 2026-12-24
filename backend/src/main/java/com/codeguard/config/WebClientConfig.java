package com.codeguard.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Configures dedicated WebClient beans for outbound GitHub and Gemini REST API calls.
 */
@Configuration
public class WebClientConfig {

    private static final int MAX_IN_MEMORY_BYTES = 10 * 1024 * 1024; // 10 MB buffer for large diffs/responses

    @Bean
    public WebClient githubWebClient(
            WebClient.Builder webClientBuilder,
            @Value("${github.api-base-url}") String apiBaseUrl,
            @Value("${github.token:}") String githubToken
    ) {
        WebClient.Builder builder = webClientBuilder.clone()
                .baseUrl(apiBaseUrl)
                .defaultHeader(HttpHeaders.USER_AGENT, "CodeGuard-AI")
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES));

        if (StringUtils.hasText(githubToken)) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + githubToken.trim());
        }

        return builder.build();
    }

    @Bean
    public WebClient githubOAuthWebClient(
            WebClient.Builder webClientBuilder
    ) {
        return webClientBuilder.clone()
                .defaultHeader(HttpHeaders.USER_AGENT, "CodeGuard-AI")
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES))
                .build();
    }

    @Bean
    public WebClient geminiWebClient(
            WebClient.Builder webClientBuilder,
            @Value("${gemini.api-base-url}") String apiBaseUrl
    ) {
        return webClientBuilder.clone()
                .baseUrl(apiBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES))
                .build();
    }
}

package com.codeguard.service;

import com.codeguard.config.WebClientConfig;
import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.entity.TeamRule;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiReviewServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void returnsEmptyListGracefullyWhenApiKeyIsBlank() {
        ExchangeFunction failIfCalled = request -> Mono.error(new AssertionError("Should not call Gemini API"));
        WebClient client = WebClient.builder().exchangeFunction(failIfCalled).build();

        GeminiReviewService service = new GeminiReviewService(client, objectMapper, "", "gemini-3.5-flash-lite");

        List<ReviewFindingDto> findings = service.reviewDiff("diff --git a/A.java b/A.java\n+int x = 1;", List.of());

        assertThat(findings).isEmpty();
    }

    @Test
    void callsGeminiEndpointWithTeamRulesAndParsesJsonArray() {
        AtomicReference<ClientRequest> captured = new AtomicReference<>();
        String modelJson = """
                [
                  {
                    "filePath": "src/Service.java",
                    "lineNumber": 24,
                    "category": "PERFORMANCE",
                    "severity": "MEDIUM",
                    "description": "N+1 query inside loop",
                    "suggestedFix": "Batch fetch entities with IN clause"
                  }
                ]
                """;
        String geminiEnvelope = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          { "text": %s }
                        ]
                      }
                    }
                  ]
                }
                """.formatted(quoteJson(modelJson));

        ExchangeFunction exchange = request -> {
            captured.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK).body(geminiEnvelope).build());
        };

        WebClient client = new WebClientConfig().geminiWebClient(
                WebClient.builder().exchangeFunction(exchange),
                "https://generativelanguage.googleapis.com/v1beta"
        );
        GeminiReviewService service = new GeminiReviewService(client, objectMapper, "test-api-key", "gemini-3.5-flash-lite");
        TeamRule rule = TeamRule.builder()
                .ruleName("Avoid N+1 queries")
                .description("Do not query DB inside loops")
                .severity(RuleSeverity.HIGH)
                .isEnabled(true)
                .build();

        List<ReviewFindingDto> findings = service.reviewDiff("diff --git a/src/Service.java b/src/Service.java\n+repo.findById(id);", List.of(rule));

        ClientRequest req = captured.get();
        assertThat(req.method()).isEqualTo(HttpMethod.POST);
        assertThat(req.url().toString()).isEqualTo(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=test-api-key"
        );
        assertThat(findings).hasSize(1);
        ReviewFindingDto finding = findings.get(0);
        assertThat(finding.filePath()).isEqualTo("src/Service.java");
        assertThat(finding.lineNumber()).isEqualTo(24);
        assertThat(finding.category()).isEqualTo(FindingCategory.PERFORMANCE);
        assertThat(finding.severity()).isEqualTo(RuleSeverity.MEDIUM);
        assertThat(finding.source()).isEqualTo(FindingSource.AI);
        assertThat(finding.description()).isEqualTo("N+1 query inside loop");
    }

    @Test
    void returnsEmptyListGracefullyOnMalformedJsonOrHttpError() {
        String badEnvelope = """
                {
                  "candidates": [
                    { "content": { "parts": [ { "text": "not valid json {" } ] } }
                  ]
                }
                """;
        WebClient badJsonClient = new WebClientConfig().geminiWebClient(
                WebClient.builder().exchangeFunction(req -> Mono.just(ClientResponse.create(HttpStatus.OK).body(badEnvelope).build())),
                "https://generativelanguage.googleapis.com/v1beta"
        );
        GeminiReviewService badJsonService = new GeminiReviewService(badJsonClient, objectMapper, "key", "gemini-3.5-flash-lite");
        assertThat(badJsonService.reviewDiff("+code", List.of())).isEmpty();

        WebClient errorClient = new WebClientConfig().geminiWebClient(
                WebClient.builder().exchangeFunction(req -> Mono.just(ClientResponse.create(HttpStatus.INTERNAL_SERVER_ERROR).body("fail").build())),
                "https://generativelanguage.googleapis.com/v1beta"
        );
        GeminiReviewService errorService = new GeminiReviewService(errorClient, objectMapper, "key", "gemini-3.5-flash-lite");
        assertThat(errorService.reviewDiff("+code", List.of())).isEmpty();
    }

    private String quoteJson(String text) {
        try {
            return objectMapper.writeValueAsString(text);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

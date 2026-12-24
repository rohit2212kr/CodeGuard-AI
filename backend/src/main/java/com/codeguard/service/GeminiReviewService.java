package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.entity.TeamRule;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calls the Google Gemini REST API to perform AI-assisted PR diff reviews using active team rules.
 */
@Slf4j
@Service
public class GeminiReviewService {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(45);
    private static final int MAX_DIFF_CHARS = 50_000;

    private final WebClient geminiWebClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public GeminiReviewService(
            @Qualifier("geminiWebClient") WebClient geminiWebClient,
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.5-flash-lite}") String model
    ) {
        this.geminiWebClient = geminiWebClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;
    }

    /**
     * Reviews the PR unified diff with Gemini, incorporating repository-specific team rules.
     * Returns an empty list gracefully when the API key is unconfigured or if the API/JSON fails.
     */
    public List<ReviewFindingDto> reviewDiff(String rawDiff, List<TeamRule> activeRules) {
        if (!StringUtils.hasText(apiKey)) {
            log.warn("Gemini API key is not configured (gemini.api-key is blank); skipping AI code review.");
            return List.of();
        }
        if (!StringUtils.hasText(rawDiff)) {
            return List.of();
        }

        Map<String, Object> requestBody = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", buildSystemPrompt(activeRules)))
                ),
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(Map.of("text", buildUserPrompt(rawDiff)))
                        )
                ),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.2
                )
        );

        try {
            String responseBody = geminiWebClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models/{model}:generateContent")
                            .queryParam("key", apiKey.trim())
                            .build(model))
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .blockOptional(REQUEST_TIMEOUT)
                    .orElse("");

            return parseGeminiResponse(responseBody);
        } catch (WebClientResponseException ex) {
            log.warn("Gemini API returned HTTP {} while reviewing diff: {}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            return List.of();
        } catch (Exception ex) {
            log.warn("Gemini AI review failed gracefully: {}", ex.getMessage());
            return List.of();
        }
    }

    private String buildSystemPrompt(List<TeamRule> activeRules) {
        StringBuilder sb = new StringBuilder("""
                You are CodeGuard AI, a senior code reviewer analyzing a GitHub pull request unified diff.
                Review ONLY added or modified lines (+ lines) for real bugs, security flaws, performance problems,
                or violations of the team rules below. Do not report generic praise or unchanged code.

                Respond ONLY with a valid JSON array (return [] if no issues are found). Each element must match:
                {
                  "filePath": "relative/path/to/file",
                  "lineNumber": 42,
                  "category": "SECURITY | BUG | PERFORMANCE | STYLE",
                  "severity": "CRITICAL | HIGH | MEDIUM | LOW",
                  "description": "Concise explanation of the issue",
                  "suggestedFix": "Concrete fix or remediation"
                }
                """);

        if (activeRules != null && !activeRules.isEmpty()) {
            sb.append("\nActive Team Rules (enforce these strictly):\n");
            for (TeamRule rule : activeRules) {
                sb.append("- [")
                        .append(rule.getSeverity())
                        .append("] ")
                        .append(rule.getRuleName());
                if (StringUtils.hasText(rule.getDescription())) {
                    sb.append(": ").append(rule.getDescription());
                }
                sb.append('\n');
            }
        }

        return sb.toString();
    }

    private String buildUserPrompt(String rawDiff) {
        String trimmedDiff = rawDiff.length() > MAX_DIFF_CHARS
                ? rawDiff.substring(0, MAX_DIFF_CHARS) + "\n... [diff truncated]"
                : rawDiff;
        return "Analyze the following unified git diff and return findings as a JSON array:\n\n```diff\n"
                + trimmedDiff
                + "\n```";
    }

    private List<ReviewFindingDto> parseGeminiResponse(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return List.of();
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                log.warn("Gemini response contained no candidates.");
                return List.of();
            }

            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (!parts.isArray() || parts.isEmpty()) {
                log.warn("Gemini response contained no content parts.");
                return List.of();
            }

            String rawText = parts.get(0).path("text").asText("");
            if (!StringUtils.hasText(rawText)) {
                return List.of();
            }

            return parseFindingsJson(stripMarkdownCodeFences(rawText));
        } catch (JsonProcessingException ex) {
            log.warn("Failed to parse Gemini HTTP response envelope: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<ReviewFindingDto> parseFindingsJson(String jsonText) {
        try {
            JsonNode parsed = objectMapper.readTree(jsonText);
            JsonNode arrayNode = parsed;
            if (parsed.isObject() && parsed.has("findings")) {
                arrayNode = parsed.get("findings");
            }
            if (!arrayNode.isArray()) {
                log.warn("Gemini JSON payload was not an array; ignoring malformed AI output.");
                return List.of();
            }

            List<ReviewFindingDto> findings = new ArrayList<>();
            for (JsonNode item : arrayNode) {
                if (!item.isObject()) {
                    continue;
                }
                String filePath = item.path("filePath").asText("").trim();
                String description = item.path("description").asText("").trim();
                if (!StringUtils.hasText(filePath) || !StringUtils.hasText(description)) {
                    continue;
                }

                Integer lineNumber = item.path("lineNumber").isIntegralNumber()
                        ? item.path("lineNumber").asInt()
                        : null;
                FindingCategory category = parseCategory(item.path("category").asText("BUG"));
                RuleSeverity severity = parseSeverity(item.path("severity").asText("MEDIUM"));
                String suggestedFix = item.path("suggestedFix").isMissingNode() || item.path("suggestedFix").isNull()
                        ? null
                        : item.path("suggestedFix").asText().trim();

                findings.add(new ReviewFindingDto(
                        filePath,
                        lineNumber,
                        category,
                        severity,
                        FindingSource.AI,
                        description,
                        StringUtils.hasText(suggestedFix) ? suggestedFix : null
                ));
            }
            return findings;
        } catch (JsonProcessingException ex) {
            log.warn("Malformed JSON returned by Gemini model; continuing without AI findings: {}", ex.getMessage());
            return List.of();
        }
    }

    private String stripMarkdownCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private FindingCategory parseCategory(String value) {
        if (!StringUtils.hasText(value)) {
            return FindingCategory.BUG;
        }
        try {
            return FindingCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return FindingCategory.BUG;
        }
    }

    private RuleSeverity parseSeverity(String value) {
        if (!StringUtils.hasText(value)) {
            return RuleSeverity.MEDIUM;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("INFO".equals(normalized) || "WARNING".equals(normalized)) {
            return RuleSeverity.LOW;
        }
        try {
            return RuleSeverity.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return RuleSeverity.MEDIUM;
        }
    }
}

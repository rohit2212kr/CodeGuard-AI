package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.service.DiffParserService.ParsedDiffLine;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Deterministic regex scanner that catches leaked credentials, tokens, and SQL concatenation in added diff lines.
 */
@Service
public class RegexScannerService {

    private static final List<SecretPatternRule> SECRET_RULES = List.of(
            new SecretPatternRule(
                    Pattern.compile("\\b(?:AKIA|ASIA)[0-9A-Z]{12,20}\\b"),
                    RuleSeverity.CRITICAL,
                    "Potential hardcoded AWS Access Key ID detected.",
                    "Move the AWS key to environment variables or an IAM role / secrets manager."
            ),
            new SecretPatternRule(
                    Pattern.compile("\\bAIza[0-9A-Za-z_-]{16,}\\b"),
                    RuleSeverity.CRITICAL,
                    "Potential hardcoded Google or Gemini API key detected.",
                    "Remove the API key from source code and load it via environment configuration."
            ),
            new SecretPatternRule(
                    Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9\\-._~+/]{16,}=*"),
                    RuleSeverity.HIGH,
                    "Potential hardcoded Bearer token detected.",
                    "Inject bearer tokens dynamically from secure runtime configuration or a secret store."
            ),
            new SecretPatternRule(
                    Pattern.compile("(?i)\\b[a-z0-9_]*(?:password|passwd|pwd|secret|api_?key|access_?key|private_?key|auth_?token|client_?secret)\\b\\s*(?:=|:=|:)\\s*[\"'](?!\\s*[\"'])(?!\\$\\{)(?!<[^>]+>)[^\"'\\r\\n]{3,}[\"']"),
                    RuleSeverity.HIGH,
                    "Potential hardcoded secret or password assignment detected.",
                    "Replace hardcoded credentials with environment variables or a secrets vault reference."
            )
    );

    private static final Pattern RAW_SQL_CONCAT_PATTERN = Pattern.compile(
            "(?i)(?:\"\\s*(?:SELECT|INSERT|UPDATE|DELETE)\\b[^\"\\r\\n]*\"|'\\s*(?:SELECT|INSERT|UPDATE|DELETE)\\b[^'\\r\\n]*')\\s*\\+"
    );

    /**
     * Scans added/modified diff lines for deterministic security anti-patterns.
     */
    public List<ReviewFindingDto> scan(List<ParsedDiffLine> addedLines) {
        if (addedLines == null || addedLines.isEmpty()) {
            return List.of();
        }

        List<ReviewFindingDto> findings = new ArrayList<>();
        for (ParsedDiffLine line : addedLines) {
            String content = line.content();
            if (content == null || content.isBlank()) {
                continue;
            }

            for (SecretPatternRule rule : SECRET_RULES) {
                if (rule.pattern().matcher(content).find()) {
                    findings.add(new ReviewFindingDto(
                            line.filePath(),
                            line.lineNumber(),
                            FindingCategory.SECURITY,
                            rule.severity(),
                            FindingSource.REGEX,
                            rule.description(),
                            rule.suggestedFix()
                    ));
                    // Avoid double-flagging the same line under both specific key and generic assignment rules.
                    break;
                }
            }

            if (RAW_SQL_CONCAT_PATTERN.matcher(content).find()) {
                findings.add(new ReviewFindingDto(
                        line.filePath(),
                        line.lineNumber(),
                        FindingCategory.SECURITY,
                        RuleSeverity.HIGH,
                        FindingSource.REGEX,
                        "Raw SQL query built with string concatenation may be vulnerable to SQL injection.",
                        "Use parameterized queries or prepared statements with bound parameters instead."
                ));
            }
        }

        return findings;
    }

    private record SecretPatternRule(
            Pattern pattern,
            RuleSeverity severity,
            String description,
            String suggestedFix
    ) {
    }
}

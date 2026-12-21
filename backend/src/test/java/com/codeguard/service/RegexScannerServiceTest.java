package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.service.DiffParserService.ParsedDiffLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RegexScannerServiceTest {

    private RegexScannerService scanner;

    @BeforeEach
    void setUp() {
        scanner = new RegexScannerService();
    }

    @Test
    void detectsHardcodedKeysPasswordsBearerTokensAndSqlConcatenation() {
        List<ParsedDiffLine> lines = List.of(
                new ParsedDiffLine("Aws.java", 10, "String aws = \"AKIAIOSFODNN7EXAMPLE\";"),
                new ParsedDiffLine("Gemini.java", 15, "String apiKey = \"AIzaSyFakeTestKey1234567890\";"),
                new ParsedDiffLine("Auth.java", 20, "String header = \"Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9\";"),
                new ParsedDiffLine("Db.java", 25, "String password = \"superSecret123\";"),
                new ParsedDiffLine("UserDao.java", 30, "String sql = \"SELECT * FROM users WHERE name = '\" + name + \"'\";")
        );

        List<ReviewFindingDto> findings = scanner.scan(lines);

        assertThat(findings).hasSize(5);
        assertThat(findings).allSatisfy(f -> {
            assertThat(f.source()).isEqualTo(FindingSource.REGEX);
            assertThat(f.category()).isEqualTo(FindingCategory.SECURITY);
        });
        assertThat(findings.get(0).severity()).isEqualTo(RuleSeverity.CRITICAL);
        assertThat(findings.get(0).lineNumber()).isEqualTo(10);
        assertThat(findings.get(1).severity()).isEqualTo(RuleSeverity.CRITICAL);
        assertThat(findings.get(1).lineNumber()).isEqualTo(15);
        assertThat(findings.get(2).severity()).isEqualTo(RuleSeverity.HIGH);
        assertThat(findings.get(2).lineNumber()).isEqualTo(20);
        assertThat(findings.get(3).severity()).isEqualTo(RuleSeverity.HIGH);
        assertThat(findings.get(3).lineNumber()).isEqualTo(25);
        assertThat(findings.get(4).severity()).isEqualTo(RuleSeverity.HIGH);
        assertThat(findings.get(4).lineNumber()).isEqualTo(30);
    }

    @Test
    void ignoresCleanCodeParameterizedQueriesAndEnvPlaceholders() {
        List<ParsedDiffLine> cleanLines = List.of(
                new ParsedDiffLine("Config.java", 5, "String password = System.getenv(\"DB_PASSWORD\");"),
                new ParsedDiffLine("App.yml", 6, "password: \"${DB_PASSWORD}\""),
                new ParsedDiffLine("Header.java", 7, "String auth = \"Bearer \" + token;"),
                new ParsedDiffLine("Repo.java", 12, "String sql = \"SELECT * FROM users WHERE id = ?\";"),
                new ParsedDiffLine("MathUtil.java", 18, "int total = a + b;")
        );

        List<ReviewFindingDto> findings = scanner.scan(cleanLines);

        assertThat(findings).isEmpty();
    }
}

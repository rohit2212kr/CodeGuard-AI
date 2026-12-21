package com.codeguard.entity;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EntityMappingTest {

    @Test
    void entityBuildersPopulateSensibleDefaults() {
        User user = User.builder()
                .githubId(1001L)
                .username("octocat")
                .build();

        Repository repo = Repository.builder()
                .user(user)
                .githubRepoId(2002L)
                .fullName("octocat/hello-world")
                .build();

        TeamRule rule = TeamRule.builder()
                .repository(repo)
                .ruleName("No hardcoded secrets")
                .severity(RuleSeverity.HIGH)
                .build();

        PullRequest pr = PullRequest.builder()
                .repository(repo)
                .prNumber(42)
                .title("Add webhook parser")
                .author("octocat")
                .headSha("abc123def456")
                .build();

        ReviewFinding finding = ReviewFinding.builder()
                .pullRequest(pr)
                .filePath("src/Main.java")
                .lineNumber(12)
                .category(FindingCategory.SECURITY)
                .severity(RuleSeverity.HIGH)
                .source(FindingSource.REGEX)
                .description("Potential hardcoded token")
                .build();

        assertThat(repo.getIsActive()).isTrue();
        assertThat(rule.getIsEnabled()).isTrue();
        assertThat(pr.getStatus()).isEqualTo(PrStatus.PENDING);
        assertThat(pr.getOverallRiskScore()).isZero();
        assertThat(finding.getIsResolved()).isFalse();
    }

    @Test
    void hibernateMetadataMatchesExpectedMySqlSchema() {
        StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySettings(Map.of(
                        AvailableSettings.DIALECT, MySQLDialect.class.getName(),
                        AvailableSettings.ALLOW_METADATA_ON_BOOT, "false"
                ))
                .build();

        try {
            Metadata metadata = new MetadataSources(registry)
                    .addAnnotatedClass(User.class)
                    .addAnnotatedClass(Repository.class)
                    .addAnnotatedClass(TeamRule.class)
                    .addAnnotatedClass(PullRequest.class)
                    .addAnnotatedClass(ReviewFinding.class)
                    .buildMetadata();

            Map<String, Table> tables = metadata.getDatabase()
                    .getDefaultNamespace()
                    .getTables()
                    .stream()
                    .collect(java.util.stream.Collectors.toMap(Table::getName, t -> t));

            assertThat(tables).containsKeys(
                    "users", "repositories", "team_rules", "pull_requests", "review_findings"
            );

            // Verify CHAR(36) UUID PK/FK mapping, VARCHAR enums, and unique constraint match V1__init.sql
            Column userIdCol = tables.get("users").getColumn(new Column("id"));
            assertThat(userIdCol.getSqlTypeCode(metadata)).isEqualTo(Types.CHAR);

            Column repoUserIdCol = tables.get("repositories").getColumn(new Column("user_id"));
            assertThat(repoUserIdCol.getSqlTypeCode(metadata)).isEqualTo(Types.CHAR);

            Column severityCol = tables.get("team_rules").getColumn(new Column("severity"));
            assertThat(severityCol.getSqlTypeCode(metadata)).isEqualTo(Types.VARCHAR);

            Column prStatusCol = tables.get("pull_requests").getColumn(new Column("status"));
            assertThat(prStatusCol.getSqlTypeCode(metadata)).isEqualTo(Types.VARCHAR);

            assertThat(tables.get("pull_requests").getUniqueKeys())
                    .containsKey("uk_pull_requests_repo_pr");
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}

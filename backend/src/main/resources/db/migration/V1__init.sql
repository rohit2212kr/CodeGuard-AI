-- CodeGuard AI - Initial MySQL 8 Schema (Phase 1)
-- Flyway owns all DDL; Hibernate runs with ddl-auto=validate.

CREATE TABLE users (
    id          CHAR(36)     NOT NULL,
    github_id   BIGINT       NOT NULL,
    username    VARCHAR(100) NOT NULL,
    email       VARCHAR(255) NULL,
    avatar_url  VARCHAR(512) NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_github_id UNIQUE (github_id),
    INDEX idx_users_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE repositories (
    id              CHAR(36)     NOT NULL,
    user_id         CHAR(36)     NOT NULL,
    github_repo_id  BIGINT       NOT NULL,
    full_name       VARCHAR(255) NOT NULL,
    webhook_secret  VARCHAR(255) NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_repositories PRIMARY KEY (id),
    CONSTRAINT uk_repositories_github_repo_id UNIQUE (github_repo_id),
    CONSTRAINT fk_repositories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_repositories_user_id (user_id),
    INDEX idx_repositories_full_name (full_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE team_rules (
    id           CHAR(36)     NOT NULL,
    repo_id      CHAR(36)     NOT NULL,
    rule_name    VARCHAR(255) NOT NULL,
    description  TEXT         NULL,
    severity     VARCHAR(20)  NOT NULL,
    is_enabled   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_team_rules PRIMARY KEY (id),
    CONSTRAINT fk_team_rules_repo FOREIGN KEY (repo_id) REFERENCES repositories (id) ON DELETE CASCADE,
    INDEX idx_team_rules_repo_id (repo_id),
    INDEX idx_team_rules_repo_enabled (repo_id, is_enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE pull_requests (
    id                  CHAR(36)     NOT NULL,
    repo_id             CHAR(36)     NOT NULL,
    pr_number           INT          NOT NULL,
    title               VARCHAR(500) NOT NULL,
    author              VARCHAR(100) NOT NULL,
    head_sha            VARCHAR(64)  NOT NULL,
    status              VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    overall_risk_score  INT          NOT NULL DEFAULT 0,
    created_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_pull_requests PRIMARY KEY (id),
    CONSTRAINT uk_pull_requests_repo_pr UNIQUE (repo_id, pr_number),
    CONSTRAINT fk_pull_requests_repo FOREIGN KEY (repo_id) REFERENCES repositories (id) ON DELETE CASCADE,
    INDEX idx_pull_requests_repo_id (repo_id),
    INDEX idx_pull_requests_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE review_findings (
    id             CHAR(36)     NOT NULL,
    pr_id          CHAR(36)     NOT NULL,
    file_path      VARCHAR(500) NOT NULL,
    line_number    INT          NULL,
    category       VARCHAR(20)  NOT NULL,
    severity       VARCHAR(20)  NOT NULL,
    source         VARCHAR(10)  NOT NULL,
    description    TEXT         NOT NULL,
    suggested_fix  TEXT         NULL,
    is_resolved    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT pk_review_findings PRIMARY KEY (id),
    CONSTRAINT fk_review_findings_pr FOREIGN KEY (pr_id) REFERENCES pull_requests (id) ON DELETE CASCADE,
    INDEX idx_review_findings_pr_id (pr_id),
    INDEX idx_review_findings_pr_severity (pr_id, severity),
    INDEX idx_review_findings_category (category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

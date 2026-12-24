-- CodeGuard AI - GitHub OAuth Access Token Persistence (MySQL 8 / TiDB compatible)

ALTER TABLE users ADD COLUMN github_access_token VARCHAR(512) NULL;
ALTER TABLE users ADD COLUMN token_updated_at DATETIME(6) NULL;

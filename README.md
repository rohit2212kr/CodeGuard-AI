# CodeGuard AI

Automated GitHub Pull Request code review and security gate powered by a hybrid **deterministic regex + Google Gemini AI** analysis pipeline, Flyway-managed MySQL 8 persistence, and a monochrome React dashboard.

---

## Overview

CodeGuard AI listens for GitHub `pull_request` webhook events (`opened` and `synchronize`), verifies webhook authenticity in constant time using HMAC-SHA256, fetches the unified diff via the GitHub REST API, and evaluates every added/modified line through a two-stage review engine:

1. **Deterministic Regex Scanner (`REGEX`)** — Instantly catches leaked AWS Access Keys (`AKIA...`/`ASIA...`), Google/Gemini API keys (`AIza...`), Bearer tokens, hardcoded password/secret assignments, and raw SQL string concatenation.
2. **Gemini AI Reviewer (`AI`)** — Evaluates the unified diff alongside repository-specific custom `team_rules` stored in MySQL, returning structured JSON findings (`SECURITY`, `BUG`, `PERFORMANCE`, `STYLE`) with line-level locations and suggested fixes.

Findings are scored into a capped `0–100` risk score (`CRITICAL: 40`, `HIGH: 25`, `MEDIUM: 10`, `LOW: 3`), persisted to MySQL, posted back to GitHub as a structured Markdown PR review (`REQUEST_CHANGES` or `COMMENT`), and surfaced in the React dashboard.

---

## Architecture Flow

```mermaid
flowchart LR
    GH["GitHub Webhook (pull_request)"] -->|"POST /api/webhooks/github"| VERIFY["HMAC-SHA256 Verifier (MessageDigest.isEqual)"]
    VERIFY -->|"Valid signature"| DIFF["GitHubApiService (GET PR diff via WebClient)"]
    DIFF --> PARSER["DiffParserService (Added lines + line numbers)"]
    PARSER --> REGEX["RegexScannerService (Secrets & SQL injection)"]
    PARSER --> GEMINI["GeminiReviewService (Diff + active team_rules)"]
    REGEX --> MERGE["CodeReviewService (Merge, deduplicate, persist)"]
    GEMINI --> MERGE
    MERGE --> SCORE["RiskScoringService (0-100 score & PR status)"]
    SCORE --> DB[("MySQL 8 + Flyway")]
    SCORE --> POSTER["GitHubReviewPosterService (POST PR Review)"]
    POSTER -->|"REQUEST_CHANGES / COMMENT"| GH
    DB --> API["Dashboard REST APIs (/api/**)"]
    API --> UI["React + Vite + Tailwind Dashboard"]
```

---

## Tech Stack

- **Backend:** Java 21, Spring Boot 3.4.13, Spring Web, Spring WebFlux (`WebClient`), Spring Data JPA (Hibernate), Bean Validation, Lombok
- **Database & Migrations:** MySQL 8, Flyway (`V1__init.sql` with `CHAR(36)` UUID PKs)
- **AI & Integrations:** Google Gemini REST API (`gemini-3.5-flash-lite`), GitHub REST API v3
- **Frontend:** React 18, Vite, Tailwind CSS, `lucide-react`
- **DevOps:** Multi-stage Docker (`maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`), Docker Compose

---

## REST API Endpoints

| Method | Endpoint | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/health` | Backend health probe (`{"status":"UP","service":"codeguard-ai"}`) | `200` |
| `GET` | `/api/auth/github/login` | Redirects to GitHub OAuth authorize URL (`repo,admin:repo_hook`) | `302` |
| `GET` | `/api/auth/github/callback` | Exchanges OAuth `code` for token, persists user, redirects to frontend | `302` |
| `GET` | `/api/auth/github/status` | Reports GitHub OAuth connection status and username | `200` |
| `GET` | `/api/github/repos` | Lists authorized user's GitHub repositories | `200`, `401` |
| `POST` | `/api/github/repos/connect` | Saves repo in DB and creates/syncs GitHub `pull_request` webhook | `201`, `400`, `401`, `403` |
| `POST` | `/api/webhooks/github` | Receives GitHub webhooks, verifies `X-Hub-Signature-256`, triggers review | `200`, `400`, `401` |
| `GET` | `/api/repositories` | Lists connected repositories (omits `webhookSecret`) | `200` |
| `POST` | `/api/repositories` | Connects a repository (`githubRepoId`, `fullName`, `webhookSecret`, `isActive`) | `201`, `400`, `409` |
| `PATCH` | `/api/repositories/{id}/toggle` | Toggles repository `isActive` status | `200`, `404` |
| `GET` | `/api/repositories/{repoId}/rules` | Lists custom team rules for a repository | `200`, `404` |
| `POST` | `/api/repositories/{repoId}/rules` | Creates a custom team rule (`ruleText`, `severity`, `isEnabled`) | `201`, `400`, `404` |
| `PATCH` | `/api/rules/{ruleId}/toggle` | Enables or disables a team rule | `200`, `404` |
| `DELETE` | `/api/rules/{ruleId}` | Deletes a team rule | `204`, `404` |
| `GET` | `/api/pull-requests` | Lists reviewed PRs newest first (supports optional `?repoId=`) | `200`, `404` |
| `GET` | `/api/pull-requests/{prId}/findings` | Lists all regex and AI findings for a pull request | `200`, `404` |

---

## Environment Variables

### Backend

| Variable | Required | Default | Description |
| :--- | :--- | :--- | :--- |
| `DB_URL` | No | `jdbc:mysql://localhost:3306/codeguard_db?...` | MySQL JDBC connection URL |
| `DB_USERNAME` | No | `root` | MySQL username |
| `DB_PASSWORD` | Yes (prod) | `""` (`root` in Docker Compose / `application-local.yml`) | MySQL password |
| `GITHUB_TOKEN` | Optional | `""` | Fallback GitHub PAT (when not using per-user OAuth tokens) |
| `GITHUB_CLIENT_ID` | Yes (OAuth) | `""` | GitHub OAuth App Client ID |
| `GITHUB_CLIENT_SECRET` | Yes (OAuth) | `""` | GitHub OAuth App Client Secret |
| `FRONTEND_URL` | Yes (prod) | `http://localhost:5173` | Deployed frontend base URL for OAuth callback redirect |
| `GITHUB_OAUTH_REDIRECT_URI` | No | `https://codeguard-ai-tahv.onrender.com/api/auth/github/callback` | OAuth callback URL registered in GitHub OAuth App |
| `GITHUB_WEBHOOK_URL` | No | `https://codeguard-ai-tahv.onrender.com/api/webhooks/github` | Webhook target URL installed automatically on connected repos |
| `GEMINI_API_KEY` | Recommended | `""` | Google Gemini API key (if blank, AI review is skipped gracefully) |
| `GEMINI_MODEL` | No | `gemini-3.5-flash-lite` | Gemini model ID used for `generateContent` |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173,http://localhost:3000` | Comma-separated allowed frontend origins (supports patterns like `https://*.vercel.app`) |

### Frontend

| Variable | Required | Default | Description |
| :--- | :--- | :--- | :--- |
| `VITE_API_BASE_URL` | No | `http://localhost:8080/api` | Base URL for the CodeGuard AI backend REST API |

---

## Local Setup

### Option 1: Docker Compose (Backend + MySQL 8)

```bash
# Set optional API keys in your shell before starting
export GITHUB_TOKEN="ghp_your_token"
export GEMINI_API_KEY="AIza_your_key"

docker compose up --build
```

The backend waits for MySQL 8's healthcheck, runs Flyway migrations automatically, and exposes `http://localhost:8080`.

### Option 2: Manual Local Development

1. **Create the MySQL 8 database:**
   ```sql
   CREATE DATABASE IF NOT EXISTS codeguard_db;
   ```
2. **Configure local secrets (gitignored):**
   Edit `backend/src/main/resources/application-local.yml` (loaded automatically when no `SPRING_PROFILES_ACTIVE` is set) or export `DB_PASSWORD`, `GITHUB_TOKEN`, and `GEMINI_API_KEY`.
3. **Run the Spring Boot backend:**
   ```bash
   cd backend
   ./mvnw spring-boot:run   # Windows PowerShell: .\mvnw.cmd spring-boot:run
   ```
4. **Run the React dashboard:**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
5. Open `http://localhost:5173` and verify the sidebar API indicator reports `API: UP`.

---

## Verification

- **Backend unit & WebMvc tests:**
  ```bash
  cd backend
  ./mvnw test              # Windows PowerShell: .\mvnw.cmd test
  ```
- **Frontend production build:**
  ```bash
  cd frontend
  npm run build
  ```

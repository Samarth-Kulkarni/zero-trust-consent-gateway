# Zero Trust Consent Gateway

A **Zero Trust Consent Gateway** combining **Keycloak (OIDC/OAuth2)**, **OpenFGA (Zanzibar ReBAC)**, **PostgreSQL**, a **Spring Boot Gateway API**, a **FastAPI AI Consent Advisor**, and a **React + Vite Dashboard** to enforce dynamic least-privilege authorization and instant consent revocation.

## Architecture

- **Frontend (`frontend/`)**: React 19 + Vite + `keycloak-js` dashboard (`http://localhost:5173`) for viewing active/revoked consents, querying the AI Consent Advisor, testing the Dual-Gate Verifier, and inspecting the live audit stream.
- **Gateway API (`backend/gateway-api/`)**: Spring Boot service (`http://localhost:8080`) implementing multi-gate verification:
  - **Gate 1 (Authentication)**: Validates Keycloak JWT/OIDC tokens.
  - **Gate 2 (Consent State)**: Verifies active, non-revoked, non-expired consent records in PostgreSQL.
  - **Gate 3 (ReBAC Authorization)**: Queries OpenFGA relationship tuples (`user`, `consent_grant`, `financial_resource`) in real time.
- **AI Engine (`ai-engine/`)**: FastAPI + scikit-learn service (`http://localhost:8000`) predicting consent risk scores and recommending least-privilege scopes.
- **Identity & Policy Infrastructure (`docker/`)**:
  - **Keycloak 26.0** (`http://localhost:8085`) with pre-imported `consent-gateway` realm.
  - **OpenFGA v1.8.0** (`http://localhost:8082` HTTP, `http://localhost:8083` gRPC, `http://localhost:3000` Playground).
  - **PostgreSQL 16** (`localhost:5433`) storing gateway consents, audit logs, Keycloak, and OpenFGA schemas.

## Quick Start (Full Live Stack)

### Prerequisites
- Docker Desktop (running)
- PowerShell (Windows) or Docker Compose v2

### Start All Services (Windows PowerShell)
1. Copy `docker/.env.example` to `docker/.env` and set your local credentials:
   ```powershell
   Copy-Item docker\.env.example docker\.env
   ```
2. Launch the stack:
   ```powershell
   .\start-live.ps1
   ```

To stop all containers:
```powershell
.\stop-live.ps1
```

### Manual Docker Compose Start
```bash
cd docker
docker compose up -d
```

## Service Endpoints & Default Credentials

| Service | URL | Notes |
| --- | --- | --- |
| Frontend UI | `http://localhost:5173` | Live Consent Dashboard |
| Gateway API | `http://localhost:8080` | Spring Boot REST & Verifier |
| AI Engine | `http://localhost:8000` | FastAPI Consent Advisor |
| Keycloak Admin | `http://localhost:8085` | Configured via `docker/.env` |
| Test User (Keycloak) | — | `alice` (configured in realm export) |
| OpenFGA HTTP API | `http://localhost:8082` | Zanzibar ReBAC engine |
| OpenFGA Playground | `http://localhost:3000` | Visual tuple & model explorer |
| PostgreSQL | `localhost:5433` | Configured via `docker/.env` |

## Repository Structure

```text
.
├── ai-engine/       # FastAPI ML service for least-privilege scope & risk scoring
├── backend/         # Spring Boot Gateway API (Maven multi-module project)
├── docker/          # Docker Compose, Postgres init SQL, Keycloak realm, OpenFGA model
├── frontend/        # React + Vite Zero Trust Consent Dashboard
├── start-live.ps1   # Automated live stack launcher & health-check script
├── stop-live.ps1    # Stops the Docker Compose stack
└── README.md
```

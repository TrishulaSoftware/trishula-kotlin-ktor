# Trishula Kotlin Ktor + Postgres Microservice

> **Architect:** Cliff Finneyfrock  
> **Repository:** [TrishulaSoftware/trishula-kotlin-ktor](https://github.com/TrishulaSoftware/trishula-kotlin-ktor)  
> **Container:** `ghcr.io/trishulasoftware/trishula-kotlin-ktor:latest`

Lightweight **Kotlin 2.0 / Ktor CIO** microservice running on `eclipse-temurin:21-jre-alpine` (non-root `trishula` user) with direct **PostgreSQL** (`:5432`) connectivity.

## Endpoints
- `GET /` — Service status, JVM version, and memory cap telemetry
- `GET /health` — Live PostgreSQL connectivity check (`SELECT version(), current_database(), current_user`)
- `GET /db/tables` — Lists `public` schema tables from Postgres

## Run Locally
```powershell
docker run --rm -d --name trishula-ktor --memory=512m --cpus=1.0 -p 8081:8080 -e DB_PASSWORD=cliffy ghcr.io/trishulasoftware/trishula-kotlin-ktor:latest
curl http://localhost:8081/health
```

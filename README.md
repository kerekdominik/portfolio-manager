# portfolio-manager
[![Backend](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud.yml/badge.svg)](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud.yml)
[![Frontend](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud-frontend.yml/badge.svg)](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud-frontend.yml)

Track your investments: stocks and cryptocurrencies, grouped, with profit and loss, composition and value on a dashboard.

| Part | What | Docs |
|---|---|---|
| `portfolio-backend` | Spring Boot REST API (Java 17, PostgreSQL, JWT) | [backend README](portfolio-backend/README.md) |
| `portfolio-frontend` | Angular 18 web app | `ng serve` (expects the backend on port 8080, override with `BACKEND_PORT`) |

## Run with Docker
```bash
cp .env.example .env        # set DB_PASSWORD and JWT_SECRET_KEY (openssl rand -base64 64)
docker compose up -d --build
```
Open <http://localhost:8082>. The data is kept in a Docker volume across restarts. Prebuilt images are published to ghcr.io by CI (`docker compose pull` instead of `--build`). Details, ports and backups: [Running in containers](portfolio-backend/README.md#running-in-containers).

## Licence
This is a personal project and **not open source**: all rights are reserved. You may read the code here, but you need written permission to run, copy, change, host or sell it. Outside contributions are not accepted. See [LICENSE](LICENSE).

# portfolio-manager

Full-stack portfolio tracker: `portfolio-backend` (Java 17, Spring Boot, Gradle) and `portfolio-frontend` (Angular 18).

## Project rules

- **Keep the GitHub project board up to date.** Board: https://github.com/users/kerekdominik/projects/4 ("Portfolio management", owner `kerekdominik`, project number 4). Whenever something is asked or being worked on, use the board and adjust its items: create an item if none exists, move it as the work progresses, close it when done. Use the `gh project` commands (for example `gh project item-list 4 --owner kerekdominik`).
- Estimate every new issue like the older ones (#69–#90): Priority (P0–P2), Size and Estimate (XS=1, S=2, M=3, L=5, XL=8) and labels.
- Link every commit and PR to a board issue (`Refs #N`). Create the issue first if none exists.
- Work on a feature branch and open a PR into `main`. Never commit directly to `main`.
- Run `./gradlew test` before committing backend changes, and `npm run architecture` and `npm test` before committing frontend changes.
- When behaviour, API endpoints or config change, update `portfolio-backend/README.md` in the same commit.

## Security and configuration

- Never hard-code secrets or API keys. Read them from environment variables. The old Alpha Vantage key is still in the git history and must stay revoked.
- Do not add new hard-coded localhost URLs. Make them configurable properties.
- The schema is managed by Flyway (`ddl-auto=validate`). Schema changes need a new `V<n>__*.sql` migration in `portfolio-backend/src/main/resources/db/migration`; never edit a migration that was already applied.

## Code conventions

- Backend layering is controller, service, repository, entity. Use DTOs at the API boundary and MapStruct for mapping. Never return entities from controllers.
- Add unit tests for every new service or entity, following the patterns in the backend README.

## Commands

- Backend (from `portfolio-backend`): `./gradlew bootRun`, `./gradlew test`, `./gradlew build`
- Frontend (from `portfolio-frontend`): `npm start`, `npm test`
- Whole stack in containers (repo root): `docker compose up -d --build`, needs a `.env` (see `.env.example`); never `docker compose down -v` on real data

## References

- Backend details (setup, API, tests, conventions): `portfolio-backend/README.md`
- Obsidian project note: `LifeOS/Own projects/portfolio-manager/Portfolio Manager.md` in the vault

## Agent skills

### Issue tracker

GitHub Issues, tracked on project board 4. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

#!/usr/bin/env bash
# Deploys a released version as PROD: scripts/prod.sh 1.1.0
set -euo pipefail

version=${1:?usage: scripts/prod.sh <version>, for example 1.1.0}
dir=${PROD_DIR:-$HOME/portfolio-manager-prod}
repo=$(cd "$(dirname "$0")/.." && pwd)
# taken from main, so it does not matter which branch is checked out
ref=${COMPOSE_REF:-origin/main}

umask 077
mkdir -p "$dir/backups"
[ "$ref" = origin/main ] && git -C "$repo" fetch -q origin main
git -C "$repo" show "$ref:compose.yaml" > "$dir/compose.yaml"

if [ ! -f "$dir/.env" ]; then
    host=$(tailscale status --json 2>/dev/null | sed -n 's/.*"DNSName": *"\([^"]*\)\.".*/\1/p' | head -n1 || true)
    url=${host:+https://$host:8443}
    cat > "$dir/.env" <<ENV
DB_USERNAME=portfolio
DB_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET_KEY=$(openssl rand -base64 64 | tr -d '\n')
FRONTEND_BIND=127.0.0.1
FRONTEND_PORT=8082
APP_FRONTEND_URL=${url:-http://localhost:8082}
IMAGE_TAG=$version
# ALPHAVANTAGE_API_KEY=
ENV
    echo "Created $dir/.env"
fi

# added after the first releases, so an existing .env may not have it
if ! grep -q '^STATEMENT_HASH_KEY=.' "$dir/.env"; then
    printf '\nSTATEMENT_HASH_KEY=%s\n' "$(openssl rand -hex 32)" >> "$dir/.env"
    echo "Added STATEMENT_HASH_KEY to $dir/.env"
fi

compose() { docker compose --project-directory "$dir" -f "$dir/compose.yaml" "$@"; }

# a new version may migrate the database, so keep a copy first
if [ -n "$(compose ps -q --status running postgres)" ]; then
    backup="$dir/backups/$(date +%F-%H%M%S)-before-$version.sql"
    compose exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > "$backup"
    echo "Database saved to $backup"
fi

sed -i "s/^IMAGE_TAG=.*/IMAGE_TAG=$version/" "$dir/.env"
# releases before the admin app have no admin image: leave it out then
if docker manifest inspect "ghcr.io/kerekdominik/portfolio-manager-admin:$version" >/dev/null 2>&1; then
    export COMPOSE_PROFILES=admin
    host=$(tailscale status --json 2>/dev/null | sed -n 's/.*"DNSName": *"\([^"]*\)\.".*/\1/p' | head -n1 || true)
    if [ -n "$host" ] && ! grep -q '^APP_ADMIN_URL=' "$dir/.env"; then
        echo "APP_ADMIN_URL=https://$host:8445" >> "$dir/.env"
    fi
else
    compose --profile admin rm --stop --force admin
    echo "No admin image for $version, the admin app is not running"
fi

compose pull --quiet
compose up -d --no-build --wait
compose ps

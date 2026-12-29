#!/usr/bin/env bash
# Dumps the PROD database and copies the dump to another machine. Meant to run nightly (scripts/systemd).
# Settings come from backup.env next to this script's data:
#   BACKUP_TARGET=host:directory   required, reachable over ssh with a key
#   SSH_CONFIG=/path/to/config     optional
#   KEEP_DAYS=30                   optional
set -euo pipefail

dir=${PROD_DIR:-$HOME/portfolio-manager-prod}
container=${BACKUP_CONTAINER:-portfolio-postgres-prod}
# shellcheck source=/dev/null
[ -f "$dir/backup.env" ] && . "$dir/backup.env"

target=${BACKUP_TARGET:?set BACKUP_TARGET=host:directory in $dir/backup.env}
keep=${KEEP_DAYS:-30}
# the directory ends up in a remote shell command, so only plain characters are accepted
[[ $target =~ ^[A-Za-z0-9][A-Za-z0-9._@-]*:[A-Za-z0-9._/-]+$ ]] || { echo "BACKUP_TARGET must be host:directory" >&2; exit 1; }
[[ $keep =~ ^[1-9][0-9]*$ ]] || { echo "KEEP_DAYS must be a positive number" >&2; exit 1; }
host=${target%%:*}
path=${target#*:}

ssh_options=(-o BatchMode=yes -o ConnectTimeout=20)
[ -n "${SSH_CONFIG:-}" ] && ssh_options+=(-F "$SSH_CONFIG")

umask 077
mkdir -p "$dir/backups"
name="nightly-$(date +%F-%H%M%S).sql.gz"
file="$dir/backups/$name"

# written under another name first, so a failed dump never looks like a backup
docker exec "$container" sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB"' | gzip > "$file.partial"
mv "$file.partial" "$file"

ssh "${ssh_options[@]}" "$host" "umask 077 && mkdir -p '$path'"
scp -q "${ssh_options[@]}" "$file" "$host:$path/$name"

checksum=$(sha256sum < "$file")
[ "$(ssh "${ssh_options[@]}" "$host" "sha256sum < '$path/$name'")" = "$checksum" ] || { echo "The copy on $host differs from the dump" >&2; exit 1; }

# only the nightly dumps expire; the ones taken before a deployment are left alone
find "$dir/backups" -maxdepth 1 -name 'nightly-*.sql.gz' -mtime "+$keep" -delete
ssh "${ssh_options[@]}" "$host" "find '$path' -maxdepth 1 -name 'nightly-*.sql.gz' -mtime '+$keep' -delete"

echo "Saved $file and copied it to $target"

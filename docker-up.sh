#!/bin/sh
set -eu
cd "$(dirname "$0")"
APP_PORT=$(sed -n 's/^server.port=//p' src/main/resources/application.properties)
export APP_PORT

# Keep Telegram links valid across container rebuilds.
if [ -z "${FUEL_QUICK_VIEW_KEY:-}" ] && ! grep -q '^FUEL_QUICK_VIEW_KEY=.' .env 2>/dev/null; then
    key=$(openssl rand -hex 32)
    (umask 077; printf '\nFUEL_QUICK_VIEW_KEY=%s\n' "$key" >> .env)
fi

# Both projects track the compiled CSS in source control.
./mvnw package -DskipTests -Dskip.npm -Dskip.installnodenpm
docker network inspect sv-distance-sync >/dev/null 2>&1 || docker network create sv-distance-sync
docker compose up -d --force-recreate

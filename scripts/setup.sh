#!/usr/bin/env sh
set -eu

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ENV_FILE="$ROOT_DIR/.env"

gen_secret() {
    openssl rand -base64 32 | tr -d '\n'
}

ensure_key() {
    key="$1"
    val="$2"
    if [ ! -f "$ENV_FILE" ] || ! grep -q "^${key}=" "$ENV_FILE"; then
        printf '%s=%s\n' "$key" "$val" >> "$ENV_FILE"
    fi
}

if [ ! -f "$ENV_FILE" ]; then
    cat > "$ENV_FILE" <<EOF
POSTGRES_USER=ecommerce
POSTGRES_PASSWORD=$(gen_secret)
JWT_SECRET=$(gen_secret)
INTERNAL_SERVICE_KEY=$(gen_secret)
APP_SITE_URL=http://localhost:3000
COOKIE_SECURE=false
DEMO_SEED_ENABLED=false
DEMO_ADMIN_PASSWORD=$(gen_secret)
TRACING_ENABLED=false
GRAFANA_ADMIN_PASSWORD=$(gen_secret)
EOF
else
    ensure_key "POSTGRES_USER" "ecommerce"
    ensure_key "POSTGRES_PASSWORD" "$(gen_secret)"
    ensure_key "JWT_SECRET" "$(gen_secret)"
    ensure_key "INTERNAL_SERVICE_KEY" "$(gen_secret)"
    ensure_key "APP_SITE_URL" "http://localhost:3000"
    ensure_key "GRAFANA_ADMIN_PASSWORD" "$(gen_secret)"
    ensure_key "DEMO_ADMIN_PASSWORD" "$(gen_secret)"
fi

mkdir -p "$ROOT_DIR/.local"
grep '^INTERNAL_SERVICE_KEY=' "$ENV_FILE" | head -n 1 | cut -d'=' -f2- | tr -d '\r\n' > "$ROOT_DIR/.local/metrics.key"

echo "Local environment is ready. Add Stripe test keys to .env when needed."

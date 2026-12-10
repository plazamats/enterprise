#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
example="$root/.env.example"
target="$root/.env"
admin_email="${1:-}"

if [ -e "$target" ]; then
  echo ".env already exists. Leaving it untouched."
  exit 0
fi

random_text() { openssl rand -base64 "$1" | tr -d '\n=+/' ; }

db_password="$(random_text 24)"
redis_password="$(random_text 24)"
jwt_secret="$(random_text 48)"
mfa_key="$(openssl rand -base64 32 | tr -d '\n')"
admin_password="$(random_text 18)Aa1!"

content="$(cat "$example")"
replace() { content="$(printf '%s\n' "$content" | sed "s|^$1=.*|$1=$2|")"; }
replace POSTGRES_PASSWORD "$db_password"
replace REDIS_PASSWORD "$redis_password"
replace JWT_SECRET "$jwt_secret"
replace MFA_ENCRYPTION_KEY "$mfa_key"
replace BOOTSTRAP_SUPERADMIN_PASSWORD "$admin_password"
if [ -n "$admin_email" ]; then
  replace BOOTSTRAP_SUPERADMIN_EMAIL "$admin_email"
fi

umask 077
printf '%s\n' "$content" > "$target"
echo "Created $target"
echo "Platform administrator password (also stored in .env): $admin_password"
if [ -z "$admin_email" ]; then
  echo "Set BOOTSTRAP_SUPERADMIN_EMAIL in .env before the first start."
fi

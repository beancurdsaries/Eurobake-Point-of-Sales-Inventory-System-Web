#!/usr/bin/env sh
# Writes deploy/k8s/base/secrets.env with random passwords and a new RS256 signing key.
# The file is git-ignored. Run once per cluster; re-running rotates every secret.
set -eu
cd "$(dirname "$0")/base"
random() { openssl rand -base64 32 | tr -d '/+=' | cut -c1-32; }
umask 077
{
  echo "SALES_CLIENT_SECRET=$(random)"
  echo "POSTGRES_ADMIN_PASSWORD=$(random)"
  echo "AUTH_DB_PASSWORD=$(random)"
  echo "SALES_DB_PASSWORD=$(random)"
  echo "MYSQL_ROOT_PASSWORD=$(random)"
  echo "INVENTORY_DB_PASSWORD=$(random)"
  printf 'JWT_PRIVATE_KEY=%s\n' "$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 2>/dev/null | awk 'BEGIN { ORS = "\\n" } 1')"
} > secrets.env
echo "Wrote $(pwd)/secrets.env"

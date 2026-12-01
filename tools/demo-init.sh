#!/bin/sh
set -eu
for script in /journal-db/demo/*.sql; do
  psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f "$script"
done
psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /journal-db/install.sql
touch "$PGDATA/journal-demo-ready"

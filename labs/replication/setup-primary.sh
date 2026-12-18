#!/bin/sh
set -eu
# Called explicitly by the lab operator, in this project's Academic container only.
psql -v ON_ERROR_STOP=1 -U academic -d academic --set=replication_password="$REPLICATION_PASSWORD" <<'SQL'
SELECT 'CREATE ROLE replicator WITH REPLICATION LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname='replicator') \gexec
ALTER ROLE replicator WITH REPLICATION LOGIN PASSWORD :'replication_password';
SQL
if ! grep -q '^host replication replicator all scram-sha-256$' "$PGDATA/pg_hba.conf"; then
  printf '\nhost replication replicator all scram-sha-256\n' >> "$PGDATA/pg_hba.conf"
fi
psql -v ON_ERROR_STOP=1 -U academic -d academic -c 'SELECT pg_reload_conf();'

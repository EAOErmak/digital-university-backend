#!/bin/sh
set -eu
export PGPASSWORD="$REPLICATION_PASSWORD"
# The official entrypoint normally fixes this; our read-only bootstrap entrypoint
# runs as postgres directly, so normalize only this dedicated volume's directory.
chmod 0700 "$PGDATA"
if [ ! -f "$PGDATA/PG_VERSION" ]; then
  # Never delete or overwrite an existing nonempty volume after a failed bootstrap.
  pg_basebackup -d 'host=academic-db port=5432 user=replicator application_name=academic_standby' -D "$PGDATA" -Fp -Xs -R --checkpoint=fast
fi
if [ ! -f "$PGDATA/standby.signal" ]; then
  echo 'Refusing to run: volume is not a standby. Inspect it; do not delete business volumes.' >&2
  exit 1
fi
exec postgres -D "$PGDATA" -c hot_standby=on

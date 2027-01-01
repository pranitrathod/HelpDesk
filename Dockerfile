FROM postgres:16-alpine
RUN apk add --no-cache busybox-extras ca-certificates && mkdir -p /srv/site/actuator && \
    echo '{"status":"UP"}' > /srv/site/actuator/health && \
    echo '<meta name="viewport" content="width=device-width"><title>HelpDesk</title><main style="max-width:540px;margin:12vh auto;font:18px system-ui;color:#22304a"><h1>HelpDesk</h1><p>We are moving support records to a new database. Please return in a few minutes.</p></main>' > /srv/site/index.html && \
    cp /srv/site/index.html /srv/site/login
COPY <<'SCRIPT' /usr/local/bin/move.sh
#!/bin/sh
set -eu
umask 077
export PGCONNECT_TIMEOUT=15 PGPORT=5432
source_db() {
  PGHOST="$HD_DB_HOST" PGUSER="$HD_DB_USER" PGPASSWORD="$HD_DB_PASSWORD" PGDATABASE="$HD_DB_NAME" "$@"
}
target_db() {
  PGHOST="$NEON_HOST" PGUSER="$NEON_USER" PGPASSWORD="$NEON_PASSWORD" PGDATABASE=helpdesk PGSSLMODE=verify-full PGSSLROOTCERT=/etc/ssl/certs/ca-certificates.crt "$@"
}
tables="select count(*) from pg_tables where schemaname='public'"
test "$(target_db psql -XAtc "$tables")" = 0
test "$(source_db psql -XAtc "$tables")" -gt 0
echo 'Both databases reachable. Waiting for the previous app to drain.'
httpd -p "$PORT" -h /srv/site
sleep 75
while [ "$(source_db psql -XAtc "select count(*) from pg_stat_activity where datname=current_database() and application_name like '%JDBC%'")" != 0 ]; do sleep 5; done
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
source_db pg_dump -Fc --no-owner --no-acl -n public -f "$dir/source.dump"
echo 'Private database snapshot complete.'
target_db pg_restore --list "$dir/source.dump" | grep -v " SCHEMA - public " > "$dir/restore.list"
target_db pg_restore -L "$dir/restore.list" --no-owner --no-acl --single-transaction --exit-on-error -d helpdesk "$dir/source.dump"
rm -f "$dir/source.dump"
query="select format('select %L, count(*) from public.%I;',tablename,tablename) from pg_tables where schemaname='public' order by tablename"
source_db psql -XAtc "$query" > "$dir/counts.sql"
echo "select sequencename,last_value from pg_sequences where schemaname='public' order by sequencename;" >> "$dir/counts.sql"
source_db psql -XAt -v ON_ERROR_STOP=1 -f "$dir/counts.sql" > "$dir/before"
target_db psql -XAt -v ON_ERROR_STOP=1 -f "$dir/counts.sql" > "$dir/after"
cmp "$dir/before" "$dir/after"
echo 'Migration verified. All public table counts and sequence values match.'
cat "$dir/after"
rm -rf "$dir"
while :; do sleep 3600; done
SCRIPT
USER postgres
ENTRYPOINT ["sh","/usr/local/bin/move.sh"]

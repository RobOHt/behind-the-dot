#!/bin/bash
# Runs once while the image is built. Creates the database, lets the API load it, and records which classes it needs.
set -euo pipefail
initdb --username=dot --auth=trust --encoding=UTF8 --locale=C.UTF-8 > /dev/null
cat /app/postgres.conf >> "$PGDATA/postgresql.conf"
pg_ctl start -w -o "-c max_wal_size=4GB" > /dev/null
createdb -U dot dot

# The image has no curl. Succeeds if the answer is a 200. A subshell, because a refused connection ends the shell.
get() (
    exec 3<> /dev/tcp/127.0.0.1/8080
    printf 'GET %s HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' "$1" >&3
    grep -q '^HTTP/1.1 200' <&3
)

run() {
    java "$@" -jar app.jar > /tmp/api.log 2>&1 &
    local pid=$! ready=
    for _ in $(seq 300); do
        if get /api/cohorts/steady/dots/51/stays 2> /dev/null; then ready=yes; break; fi
        kill -0 $pid || break
        sleep 1
    done
    [ "$ready" ] || { tail -30 /tmp/api.log; exit 1; }
    get /api/cohorts/steady/dashboard
    get /api/alert-preview
    kill $pid
    wait $pid || true
}
run
# The scores are the last thing to be loaded.
test "$(psql -U dot dot -Atc 'select count(*) from prediction')" -gt 1000000
run -XX:ArchiveClassesAtExit=/app/classes.jsa
psql -U dot dot -qc checkpoint
pg_ctl stop -w -m fast > /dev/null
rm -f /app/data/calendar.csv.gz /app/data/scores.csv.gz

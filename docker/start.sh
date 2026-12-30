#!/bin/bash
# Starts Postgres and then the API. If either of them ends, the container ends too.
set -euo pipefail
rm -f "$PGDATA/postmaster.pid"
# No socket file, because some hosts mount an empty /run and there is nowhere to put it.
postgres -c unix_socket_directories='' &
for _ in $(seq 300); do
    pg_isready -q -h 127.0.0.1 -U dot && break
    kill -0 $! || exit 1
    sleep 0.1
done
# The schema and the data are in the image. Liquibase would only look up the name of the machine, which takes 40
# seconds to fail where there is no DNS.
export SPRING_LIQUIBASE_ENABLED=false
java -XX:SharedArchiveFile=/app/classes.jsa -XX:+UseSerialGC -Xmx512m -jar app.jar &
trap 'kill $(jobs -p)' TERM INT
wait -n

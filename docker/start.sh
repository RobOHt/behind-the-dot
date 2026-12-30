#!/bin/bash
set -euo pipefail
rm -f "$PGDATA/postmaster.pid"
pg_ctl start -W -l /tmp/postgres.log > /dev/null
trap 'kill -TERM $java; wait $java; pg_ctl stop -m fast' TERM INT
java -XX:SharedArchiveFile=/app/classes.jsa -XX:TieredStopAtLevel=${JIT_LEVEL:-4} -XX:+UseSerialGC -Xmx512m -jar app.jar &
java=$!
wait $java

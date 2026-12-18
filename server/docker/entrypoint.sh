#!/bin/sh
set -eu

# Railway mounts its volume as root. Prepare only the mount root, never recursively
# change ownership of existing data, then drop privileges before any application code.
if [ "$(id -u)" = 0 ]; then
    mkdir -p /data
    chown 10001:10001 /data
    exec setpriv --reuid=10001 --regid=10001 --clear-groups /app/bin/server "$@"
fi

exec /app/bin/server "$@"

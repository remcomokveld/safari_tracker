#!/usr/bin/env bash
set -euo pipefail

image="${1:-safari-community:railway}"
scratch="$(mktemp -d)"
container="safari-railway-smoke-$$-${RANDOM}"
data="${container}-data"
credentials="${container}-credentials"
cleanup() {
    docker rm -f "$container" >/dev/null 2>&1 || true
    docker volume rm "$data" "$credentials" >/dev/null 2>&1 || true
    rm -rf "$scratch"
}
trap cleanup EXIT
docker volume create "$data" >/dev/null
docker volume create "$credentials" >/dev/null
for tester in alice bob; do
    docker run --rm --mount "type=volume,src=$credentials,dst=/data" \
        "$image" issue-token "$tester" /data/testers.json > "$scratch/$tester"
done
docker run --rm --entrypoint cat --mount "type=volume,src=$credentials,dst=/data" \
    "$image" /data/testers.json > "$scratch/seed.json"
seed="$(cat "$scratch/seed.json")"
docker run --rm --user 0 --entrypoint sh --mount "type=volume,src=$data,dst=/data" \
    "$image" -c 'chown 0:0 /data; touch /data/unrelated; chmod 600 /data/unrelated'

start() {
    docker run -d --name "$container" --user 0 --memory=512m -p 127.0.0.1::8080 \
        --mount "type=volume,src=$data,dst=/data" \
        -e TESTER_TOKENS_PATH=/data/access/testers.json -e "TESTER_BOOTSTRAP_JSON=$seed" \
        "$image" >/dev/null
    url="http://$(docker port "$container" 8080/tcp)"
    for ((attempt = 0; attempt < 20; attempt++)); do
        if curl --fail --silent --max-time 2 "$url/health" >/dev/null; then return; fi
        sleep 1
    done
    docker logs "$container" >&2
    exit 1
}
request() {
    curl --silent --show-error --max-time 10 -o "$scratch/response" -w '%{http_code}' \
        -H "Authorization: Bearer $(cat "$scratch/$1")" "${@:2}"
}

echo 'Checking root-owned mount initialization and JVM privilege drop'
start
[[ "$(docker exec "$container" awk '/^Uid:/ {print $2}' /proc/1/status)" == '10001' ]]
[[ "$(docker exec "$container" stat -c %u /data/unrelated)" == '0' ]]
[[ "$(curl --silent --max-time 10 -o /dev/null -w '%{http_code}' "$url/v1/sightings")" == '401' ]]
payload='{"id":"00000000-0000-4000-8000-000000000002","speciesId":"ZAF-KNP-MAM-077","observedAt":"2026-12-18T10:00:00.123456789Z","latitude":-24.9,"longitude":31.5}'
[[ "$(request alice -H 'Content-Type: application/json' --data "$payload" "$url/v1/sightings")" == '201' ]]
[[ "$(request alice -H 'Content-Type: application/json' --data "$payload" "$url/v1/sightings")" == '200' ]]
docker exec --user 10001:10001 "$container" /app/bin/server revoke-token alice /data/access/testers.json
[[ "$(request alice "$url/v1/sightings")" == '401' ]]
docker stop --time 10 "$container" >/dev/null
docker rm "$container" >/dev/null

echo 'Checking stale bootstrap cannot undo revocation after replacement'
start
[[ "$(request alice "$url/v1/sightings")" == '401' ]]
[[ "$(request bob "$url/v1/sightings?after=0")" == '200' ]]
[[ "$(cat "$scratch/response")" == *'"observedAt":"2026-12-18T10:00:00.123456789Z"'* ]]
[[ "$(request bob "$url/v1/sightings?after=1")" == '200' ]]
[[ "$(cat "$scratch/response")" == '{"items":[],"nextCursor":1}' ]]
echo 'Railway volume/bootstrap smoke test passed; temporary resources are removed automatically'

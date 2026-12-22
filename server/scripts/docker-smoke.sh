#!/usr/bin/env bash
set -euo pipefail

smoke_image="${1:-safari-community:dev}"
smoke_root="$(cd "$(dirname "$0")/../.." && pwd)"
smoke_dir="$(mktemp -d)"
smoke_container="safari-community-smoke-$$-${RANDOM}"
smoke_volume="${smoke_container}-data"
smoke_url=""

cleanup() {
    docker rm -f "$smoke_container" >/dev/null 2>&1 || true
    docker volume rm "$smoke_volume" >/dev/null 2>&1 || true
    rm -rf "$smoke_dir"
}
trap cleanup EXIT

docker volume create "$smoke_volume" >/dev/null
docker run --rm --mount "type=volume,src=$smoke_volume,dst=/data" \
    "$smoke_image" issue-token smoke /data/testers.json > "$smoke_dir/token"
smoke_token="$(cat "$smoke_dir/token")"

get_api() {
    curl -H "Authorization: Bearer $smoke_token" "$@"
}

wait_for_server() {
    smoke_url="http://$(docker port "$smoke_container" "$1/tcp")"
    for ((smoke_attempt = 0; smoke_attempt < 15; smoke_attempt++)); do
        if curl --fail --silent --max-time 2 "$smoke_url/health" > /dev/null; then return; fi
        sleep 1
    done
    docker logs "$smoke_container" >&2
    echo "Server did not become healthy" >&2
    exit 1
}

smoke_payload='{"id":"00000000-0000-4000-8000-000000000001","speciesId":"ZAF-KNP-MAM-077","observedAt":"2026-12-18T10:00:00.123456789Z","latitude":-24.9,"longitude":31.5}'

post_sighting() {
    curl --fail-with-body --silent --show-error --max-time 10 \
        -o "$smoke_dir/response" -w '%{http_code}' \
        -H "Authorization: Bearer $smoke_token" -H 'Content-Type: application/json' --data "$smoke_payload" \
        "$smoke_url/v1/sightings"
}

echo 'Checking default port, non-root runtime and new sighting'
docker run -d --name "$smoke_container" --memory=512m \
    -p 127.0.0.1::8080 -e TESTER_TOKENS_PATH=/data/testers.json \
    --mount "type=volume,src=$smoke_volume,dst=/data" "$smoke_image" >/dev/null
wait_for_server 8080
[[ "$(docker exec "$smoke_container" id -u)" == '10001' ]]
[[ "$(curl --silent --show-error --max-time 10 -o "$smoke_dir/unauthorized" -w '%{http_code}' "$smoke_url/v1/sightings")" == '401' ]]
[[ "$(post_sighting)" == '201' ]]
[[ "$(post_sighting)" == '200' ]]
docker stop --time 10 "$smoke_container" >/dev/null
docker rm "$smoke_container" >/dev/null

echo 'Checking volume recovery, overridden port and read-only catalogue mount'
sed 's/"revision": 1,/"revision": 2,/' "$smoke_root/community/src/commonMain/composeResources/files/park-catalogue.json" > "$smoke_dir/catalogue.json"
chmod 644 "$smoke_dir/catalogue.json"
docker run -d --name "$smoke_container" --memory=512m \
    -e PORT=9090 -e TESTER_TOKENS_PATH=/data/testers.json -e CATALOGUE_PATH=/config/catalogue.json \
    -p 127.0.0.1::9090 \
    --mount "type=volume,src=$smoke_volume,dst=/data" \
    --mount "type=bind,src=$smoke_dir/catalogue.json,dst=/config/catalogue.json,readonly" \
    "$smoke_image" >/dev/null
wait_for_server 9090
[[ "$(post_sighting)" == '200' ]]
smoke_feed="$(get_api --fail --silent --show-error --max-time 10 "$smoke_url/v1/sightings?after=0")"
[[ "$smoke_feed" == *'"observedAt":"2026-12-18T10:00:00.123456789Z"'* ]]
[[ "$(get_api --fail --silent --show-error --max-time 10 "$smoke_url/v1/sightings?after=1")" == '{"items":[],"nextCursor":1}' ]]
smoke_catalogue="$(get_api --fail --silent --show-error --max-time 10 "$smoke_url/v1/parks/ZAF-KNP/catalogue?afterRevision=1")"
[[ "$smoke_catalogue" == *'"revision":2'* ]]
[[ "$(get_api --silent --show-error --max-time 10 -o "$smoke_dir/unchanged" -w '%{http_code}' "$smoke_url/v1/parks/ZAF-KNP/catalogue?afterRevision=2")" == '204' ]]
[[ ! -s "$smoke_dir/unchanged" ]]
echo 'Checking live token revocation'
docker run --rm --mount "type=volume,src=$smoke_volume,dst=/data" \
    "$smoke_image" revoke-token smoke /data/testers.json
[[ "$(get_api --silent --show-error --max-time 10 -o "$smoke_dir/revoked" -w '%{http_code}' "$smoke_url/v1/sightings")" == '401' ]]
curl --fail --silent --show-error --max-time 10 "$smoke_url/health" > /dev/null
echo 'Docker smoke test passed; isolated test container and volume are removed automatically'

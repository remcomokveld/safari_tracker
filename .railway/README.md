# Railway private testing

This is a proposed single-instance testing deployment, separate from production readiness. It builds the repository's `main` branch using `server/Dockerfile`, mounts a 1 GiB persistent volume at `/data`, checks `/health`, and requests daily/weekly volume backups in Amsterdam. Merge the deployment preparation before deploying from `main`. Confirm region availability, workspace billing and backup support before applying.

The configuration uses Railway's current TypeScript infrastructure format rather than deprecated `railway.toml`/JSON. Validate locally:

```sh
npm --prefix .railway ci --ignore-scripts --registry=https://registry.npmjs.org
npm --prefix .railway run check
```

Use connected Railway tooling to review/create the equivalent resources, or the Railway CLI's IaC plan/apply workflow with this directory as the configuration root. Type checking validates the SDK contract; it does not establish account permissions or provision resources. Generate a Railway public domain for service port 8080 after deployment; Railway supplies HTTPS. Do not configure multiple replicas or replace/reset the volume beneath existing Android caches.

## First access

Build the operator distribution and issue a separate token for each tester:

```sh
./gradlew -p server-build :server:installDist
server/build/install/server/bin/server issue-token alice /tmp/safari-testers.json
```

Deliver the printed bearer token privately. Set the Railway service variable `TESTER_BOOTSTRAP_JSON` to the contents of that hash-only JSON file before its first successful startup. Do not commit either file or token. The configuration deliberately leaves this variable under operator control. The application validates the seed and atomically creates `/data/access/testers.json` only if that file is absent. Missing/invalid credentials fail startup. An existing credential file always wins, so stale seed configuration cannot re-enable revoked testers. Remove the bootstrap variable after successful provisioning; retain the credential file on the volume.

Railway mounts volumes as root. `RAILWAY_RUN_UID=0` allows the container entrypoint to prepare the `/data` mount directory, then immediately execute the JVM as UID/GID 10001. It does not recursively change ownership of other files. If restoring data, restore its application-owned files with UID/GID 10001 as well. Outside Railway the image still defaults to UID 10001.

Use a Railway service shell to issue/revoke later credentials directly on the persistent volume:

```sh
/app/bin/server issue-token bob /data/access/testers.json
/app/bin/server revoke-token alice /data/access/testers.json
```

Treat shell output containing a newly issued token as confidential. Revocation takes effect without restarting. Back up SQLite and the credential file together and test restoration into a separate environment. Backup scheduling is configuration, not evidence of a successful restore.

## Acceptance before inviting testers

Check HTTPS `/health` returns 200 and unauthenticated `/v1/sightings` returns 401. With an isolated tester, verify an identical sighting retry returns 200 after its initial 201, incremental download survives a redeployment, and revoked credentials return 401. Use the debug app's separate Safari tester access launcher to enter the HTTPS URL and individual token. Release sync remains disabled.

Local equivalents:

```sh
docker build -f server/Dockerfile -t safari-community:railway .
bash server/scripts/docker-smoke.sh safari-community:railway
bash server/scripts/railway-smoke.sh safari-community:railway
```

One volume means one instance and brief replacement downtime. Quotas are process-local; accounts, moderation, distributed abuse protection, production operational monitoring and recovery procedures remain future work. Tile delivery is deferred until the MapLibre workstream defines its requirements. No Railway resources or billing are created by these local checks.

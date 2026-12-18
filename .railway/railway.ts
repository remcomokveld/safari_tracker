import { defineRailway, github, project, service, volume } from "railway/iac";

// One regional instance and one persistent SQLite volume for private testing.
const region = "europe-west4-drams3a";

export default defineRailway(() => {
  const data = volume("community-data", { region, sizeMB: 1024 });
  const api = service("safari-community", {
    source: github("remcomokveld/safari_tracker", { branch: "main" }),
    build: {
      builder: "DOCKERFILE",
      dockerfilePath: "server/Dockerfile",
      watchPatterns: ["server/**", "server-build/**", "community/**", "gradle/**", "gradlew", ".dockerignore"],
    },
    replicas: { [region]: 1 },
    healthcheck: "/health",
    healthcheckTimeout: 60,
    volumeMounts: { "/data": { ...data, backupSchedules: ["DAILY", "WEEKLY"] } },
    env: {
      BIND_HOST: "0.0.0.0",
      PORT: "8080",
      DATABASE_PATH: "/data/community.sqlite",
      TESTER_TOKENS_PATH: "/data/access/testers.json",
      // Entrypoint handles the root-owned volume, then runs Java as UID 10001.
      RAILWAY_RUN_UID: "0",
    },
  });
  return project("safari-tracker-testing", {
    resources: [api, data],
    // Bootstrap hashes are supplied privately at deployment, never owned by source control.
    variables: { ignore: ["safari-community/TESTER_BOOTSTRAP_JSON"] },
  });
});

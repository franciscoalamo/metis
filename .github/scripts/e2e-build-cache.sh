#!/usr/bin/env bash
set -euo pipefail

mode="$1"
cd e2e
docker compose --env-file .env.fixture config --format json \
  | jq --arg mode "$mode" '{
      services: (.services
        | with_entries(select(.value.build != null))
        | with_entries(.value = {
            build: ({cache_from: ["type=gha,scope=e2e-\(.key)"]}
              + (if $mode == "write"
                 then {cache_to: ["type=gha,scope=e2e-\(.key),mode=max,ignore-error=true"]}
                 else {} end))
          }))
    }' > compose.cache.yml
echo "[e2e-build-cache] $mode cache for $(jq -r '.services | keys | join(", ")' compose.cache.yml)"

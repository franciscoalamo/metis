FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS pruner
WORKDIR /app
COPY . .
RUN bunx turbo@2.11.7 prune @metis/gateway-cloudflare --docker

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS deps
WORKDIR /app
COPY --from=pruner /app/out/json/ .
RUN bun install --frozen-lockfile
COPY --from=pruner /app/out/full/ .

FROM node:26-slim@sha256:0d1e33586362bb9e608c4e751e7a9e7edb55c9ac11461ed5666af696cc461dd4
WORKDIR /app
COPY --from=deps /app /app
COPY e2e/gateway-cloudflare/wrangler.jsonc e2e/gateway-cloudflare/start.sh /e2e/
COPY e2e/tls/gateway-cloudflare/ /e2e/tls/gateway-cloudflare/
COPY e2e/tls/ca.crt /e2e/tls/ca.crt
WORKDIR /app/apps/gateway-cloudflare
CMD ["sh", "/e2e/start.sh"]

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS pruner
WORKDIR /app
COPY . .
RUN bunx turbo@2.11.7 prune @metis/gateway-resend --docker

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b
WORKDIR /app
ENV NODE_ENV=production
COPY --from=pruner /app/out/json/ .
RUN bun install --frozen-lockfile --production \
 && find node_modules -path '*libsql*' -name '*-gnu*' -prune -exec rm -rf {} +
COPY --from=pruner /app/out/full/ .
COPY e2e/tls/ca.crt /e2e/tls/ca.crt
WORKDIR /app/apps/gateway-resend
CMD ["sh", "-c", "bun run scripts/apply-schema.ts && exec bun run src/server.ts"]

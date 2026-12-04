FROM golang:1.27-alpine@sha256:70bd7ddea8b6cbe5d6943cde279d6b67feb10cc924fb9100d1d8757c1575b280 AS cli
WORKDIR /src
COPY apps/cli/go.mod apps/cli/go.sum ./
RUN go mod download
COPY apps/cli/ ./
ARG CLI_VERSION
ARG CLI_NEXT_VERSION
ARG E2E_CA
ARG TARGETARCH
RUN set -eu; \
    for version in "$CLI_VERSION" "$CLI_NEXT_VERSION"; do \
      CGO_ENABLED=0 GOARCH="$TARGETARCH" go build -buildvcs=false -trimpath -tags e2e \
        -ldflags "-s -w -X github.com/trymetis/metis/apps/cli/internal/version.Version=$version -X main.e2eCA=$E2E_CA" \
        -o "/out/cli/v$version/metis-linux-$TARGETARCH" ./cmd/metis; \
      (cd "/out/cli/v$version" && sha256sum "metis-linux-$TARGETARCH" > SHA256SUMS); \
    done; \
    cp "/out/cli/v$CLI_NEXT_VERSION/metis-linux-$TARGETARCH" "/out/cli/v$CLI_NEXT_VERSION/SHA256SUMS" /out/cli/

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS cloudflare-pruner
WORKDIR /app
COPY . .
RUN bunx turbo@2.11.7 prune @metis/gateway-cloudflare --docker

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS cloudflare-deps
WORKDIR /app
COPY --from=cloudflare-pruner /app/out/json/ .
RUN bun install --frozen-lockfile
COPY --from=cloudflare-pruner /app/out/full/ .

FROM node:26-slim@sha256:0266f6c9d930c7e62881a56f737231ea23fc02b0e96703da0784a09032f71389 AS cloudflare
COPY --from=cloudflare-deps /app /app
WORKDIR /app/apps/gateway-cloudflare
ENV WRANGLER_SEND_METRICS=false
RUN node node_modules/wrangler/bin/wrangler.js deploy --dry-run --outdir dist

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS ses-pruner
WORKDIR /app
COPY . .
RUN bunx turbo@2.11.7 prune @metis/gateway-ses --docker

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS ses
WORKDIR /app
COPY --from=ses-pruner /app/out/json/ .
RUN bun install --frozen-lockfile
COPY --from=ses-pruner /app/out/full/ .
WORKDIR /app/apps/gateway-ses
RUN bun run build

FROM oven/bun:1-alpine@sha256:da816670775f4c2b4e990b6b1847cf5540dcdc721a42033dd331ce7a88ba6a3b AS zips
RUN apk add --no-cache zip
ARG GATEWAY_CLOUDFLARE_VERSION
ARG GATEWAY_SES_VERSION
COPY --from=cloudflare /app/apps/gateway-cloudflare/dist/index.js /app/apps/gateway-cloudflare/dist/index.js.map /work/cloudflare/
COPY --from=ses /app/apps/gateway-ses/dist/index.mjs /work/ses/
RUN set -eu; \
    cloudflare="/out/gateway-cloudflare/v$GATEWAY_CLOUDFLARE_VERSION"; \
    ses="/out/gateway-ses/v$GATEWAY_SES_VERSION"; \
    mkdir -p "$cloudflare" "$ses"; \
    (cd /work/cloudflare && zip -qX "$cloudflare/gateway-cloudflare.zip" index.js index.js.map); \
    (cd /work/ses && zip -qX "$ses/gateway-ses.zip" index.mjs); \
    (cd "$cloudflare" && sha256sum gateway-cloudflare.zip > SHA256SUMS); \
    (cd "$ses" && sha256sum gateway-ses.zip > SHA256SUMS)

FROM scratch
COPY --from=cli /out/ /
COPY --from=zips /out/ /

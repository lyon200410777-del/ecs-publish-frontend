FROM node:20-alpine AS frontend-builder
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM golang:1.24-alpine AS backend-builder
WORKDIR /src/backend
COPY backend/go.mod backend/go.sum ./
RUN go mod download
COPY backend/ ./
COPY VERSION /src/VERSION
ARG APP_VERSION=""
ARG GIT_SHA=""
ARG BUILD_TIME=""
ARG ACR_REPOSITORY="hejingyuecs/ecs001"
RUN version="${APP_VERSION:-$(tr -d '[:space:]' < /src/VERSION)}" && \
    CGO_ENABLED=0 go build -trimpath \
      -ldflags="-s -w -X 'main.Version=${version}' -X 'main.Commit=${GIT_SHA:-unknown}' -X 'main.BuildTime=${BUILD_TIME:-unknown}' -X 'main.ACRRepository=${ACR_REPOSITORY}'" \
      -o /out/ecs-showcase ./cmd/ecs-showcase

FROM alpine:3.21
RUN apk add --no-cache ca-certificates tzdata && \
    addgroup -S -g 10001 app && adduser -S -D -H -u 10001 -G app app && \
    mkdir -p /app /data && chown 10001:10001 /data
WORKDIR /app
COPY --from=backend-builder /out/ecs-showcase /usr/local/bin/ecs-showcase
COPY --from=frontend-builder /src/frontend/dist /app/dist
COPY content/ /app/content/
ENV APP_ADDR=:8080 \
    APP_DB_PATH=/data/showcase.db \
    APP_CONTENT_DIR=/app/content \
    APP_STATIC_DIR=/app/dist \
    APP_MEM_LIMIT_MB=128
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1
ENTRYPOINT ["/usr/local/bin/ecs-showcase"]
CMD ["serve"]

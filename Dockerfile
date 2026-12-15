# Stage 1: Build hashed static assets & release manifest (zero external npm deps)
FROM node:20-alpine AS builder

WORKDIR /app

ARG APP_VERSION=""
ARG BUILD_SOURCE="Alibaba Cloud ACR"
ARG ACR_REPOSITORY="hejingyuecs/ecs001"
ARG GIT_SHA=""
ARG GIT_TAG=""
ARG GIT_BRANCH=""
ARG COMMIT_MESSAGE=""

ENV APP_VERSION=${APP_VERSION} \
    BUILD_SOURCE=${BUILD_SOURCE} \
    ACR_REPOSITORY=${ACR_REPOSITORY} \
    GIT_SHA=${GIT_SHA} \
    GIT_TAG=${GIT_TAG} \
    GIT_BRANCH=${GIT_BRANCH} \
    COMMIT_MESSAGE=${COMMIT_MESSAGE}

COPY package.json VERSION ./
COPY scripts ./scripts
COPY src ./src

RUN npm run build

# Stage 2: Ultra-lightweight non-root Nginx runtime tailored for 2C2G ECS
FROM nginxinc/nginx-unprivileged:1.27-alpine

LABEL org.opencontainers.image.title="ecs-publish-frontend" \
      org.opencontainers.image.description="CI/CD showcase frontend for Alibaba Cloud ACR + ECS (2C2G)" \
      org.opencontainers.image.source="https://github.com/lyon200410777-del/ecs-publish-frontend"

COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

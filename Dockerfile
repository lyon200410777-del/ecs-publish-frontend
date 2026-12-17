FROM node:20-alpine AS frontend-builder
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21-alpine AS backend-builder
WORKDIR /src/backend
COPY backend/pom.xml ./
RUN mvn dependency:go-offline -B
COPY backend/ ./
COPY VERSION /src/VERSION
COPY content/ /src/content/
COPY --from=frontend-builder /src/frontend/dist/ /src/frontend/dist/
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache tzdata && \
    addgroup -S -g 10001 app && adduser -S -D -H -u 10001 -G app app && \
    mkdir -p /app /data/uploads && chown 10001:10001 /app /data/uploads
WORKDIR /app
COPY --from=backend-builder /src/backend/target/app.jar /app/app.jar
# 逐个复制 7 个发布文件，防止打包 ECS 本机的 .env 和 data/。
COPY deploy/docker-compose.yml /opt/deploy/
COPY deploy/deploy.sh /opt/deploy/
COPY deploy/rollback.sh /opt/deploy/
COPY deploy/backup-mysql.sh /opt/deploy/
COPY deploy/restore-mysql.sh /opt/deploy/
COPY deploy/.env.example /opt/deploy/
COPY deploy/nginx-host.conf.example /opt/deploy/
RUN chown -R root:root /opt/deploy && \
    chmod 0755 /opt/deploy/*.sh && \
    chmod 0644 /opt/deploy/docker-compose.yml /opt/deploy/.env.example /opt/deploy/nginx-host.conf.example
ENV APP_UPLOAD_DIR=/data/uploads \
    JAVA_OPTS="-Xms128m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC"
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=30s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar \"$@\"", "java"]

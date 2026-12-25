FROM node:22-bookworm-slim AS web
WORKDIR /build
COPY frontend/package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm test && npm run build

FROM maven:3.9-eclipse-temurin-17 AS server
WORKDIR /build
COPY backend/pom.xml ./
COPY backend/src ./src
RUN --mount=type=cache,target=/root/.m2 mvn --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:17-jre-alpine AS app
RUN apk add --no-cache curl \
    && addgroup -S -g 10001 dims && adduser -S -D -u 10001 -G dims dims \
    && mkdir -p /var/dims/uploads /var/dims/reports /var/log/dims \
    && chown -R dims:dims /var/dims /var/log/dims
WORKDIR /opt/dims/backend
COPY --from=web /build/dist /opt/dims/frontend
COPY --from=server /build/target/dims-backend-*.jar ./casebook.jar
COPY ops/application-container.yml /etc/dims/application-container.yml
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=container SPRING_CONFIG_ADDITIONAL_LOCATION=file:/etc/dims/
EXPOSE 8443
ENTRYPOINT ["java", "-jar", "casebook.jar"]

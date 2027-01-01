# Same-site image: React build, nginx, and the Spring Boot API on one Azure host.
FROM node:24-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
ARG VITE_AUTH_MODE=azure
ARG VITE_AZURE_TENANT_ID
ARG VITE_AZURE_SPA_CLIENT_ID
ARG VITE_AZURE_API_CLIENT_ID
ENV VITE_AUTH_MODE=$VITE_AUTH_MODE
ENV VITE_AZURE_TENANT_ID=$VITE_AZURE_TENANT_ID
ENV VITE_AZURE_SPA_CLIENT_ID=$VITE_AZURE_SPA_CLIENT_ID
ENV VITE_AZURE_API_CLIENT_ID=$VITE_AZURE_API_CLIENT_ID
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS backend
WORKDIR /backend
COPY backend/pom.xml ./
COPY backend/src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends nginx wget \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=backend /backend/target/azure-saml-oauth-0.1.0.jar /app/app.jar
COPY --from=frontend /frontend/dist /app/static
COPY backend/src/main/resources/credentials/sp.crt /app/credentials/sp.crt
COPY deploy/nginx.conf /etc/nginx/nginx.conf
COPY deploy/start.sh /app/start.sh
RUN chmod +x /app/start.sh \
    && mkdir -p /app/credentials /var/lib/nginx /var/log/nginx \
    && rm -f /etc/nginx/sites-enabled/default
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]

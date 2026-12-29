# syntax=docker/dockerfile:1

# ---- build: Angular production bundle -----------------------------------------------------------
FROM node:20-alpine AS build
WORKDIR /app

# Lockfile first, so the npm layer is reused until the dependencies change
COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# the release workflow passes the version of the tag; the app shows it at the bottom of the page
ARG APP_VERSION=dev
RUN echo "export const APP_VERSION = '${APP_VERSION}';" > src/version.ts
RUN npm run build && npm run build:admin

# ---- admin: the admin app, built with --target admin --------------------------------------------
FROM nginxinc/nginx-unprivileged:alpine AS admin
COPY nginx-admin.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/admin/browser /usr/share/nginx/html

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

# ---- runtime: unprivileged nginx serves the files and proxies /api to the backend --------------
# Keep this stage last: it is what a build without --target produces.
FROM nginxinc/nginx-unprivileged:alpine AS runtime
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/portfolio-frontend/browser /usr/share/nginx/html

EXPOSE 8080
# 127.0.0.1 on purpose: "localhost" can resolve to ::1 while nginx only listens on IPv4
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

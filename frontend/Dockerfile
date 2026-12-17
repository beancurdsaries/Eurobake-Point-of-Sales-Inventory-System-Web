# syntax=docker/dockerfile:1.7
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json yarn.lock ./
RUN --mount=type=cache,target=/usr/local/share/.cache/yarn yarn install --frozen-lockfile --non-interactive
COPY . .
ARG GIT_COMMIT=unknown
ARG APP_VERSION=
ENV GIT_COMMIT=${GIT_COMMIT} APP_VERSION=${APP_VERSION}
RUN yarn build

# Unprivileged variant: runs as uid 101 and listens on 8080, so pods need no root.
FROM nginxinc/nginx-unprivileged:1.31-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
COPY --from=build /app/dist/maintenance /usr/share/nginx/html/maintenance
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s CMD wget -qO- http://127.0.0.1:8080/healthz >/dev/null || exit 1

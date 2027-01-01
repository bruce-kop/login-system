# syntax=docker/dockerfile:1.7

FROM node:20-alpine AS build

WORKDIR /workspace

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
ARG VITE_API_BASE_URL=/api
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN npm run build && test -f dist/index.html

FROM nginxinc/nginx-unprivileged:1.27-alpine

COPY --from=build --chown=101:101 /workspace/dist /usr/share/nginx/html
COPY --chown=0:0 nginx/default.conf /etc/nginx/conf.d/default.conf

USER 101:101
EXPOSE 8080
STOPSIGNAL SIGQUIT

HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=3 \
    CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:8080/nginx-health"]

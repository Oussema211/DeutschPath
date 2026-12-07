# syntax=docker/dockerfile:1
# Production web image: builds the Angular app, serves it with nginx and proxies /api to the API.

FROM node:22-alpine AS build
WORKDIR /src
# pnpm version comes from package.json "packageManager".
RUN corepack enable
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN --mount=type=cache,target=/root/.local/share/pnpm/store pnpm install --frozen-lockfile
COPY . .
RUN pnpm build

FROM nginx:1.27-alpine
ENV API_UPSTREAM=http://api:8088
# Literal "$host" (nginx variable) unless the API is a separate public host; see nginx.conf.
ENV API_HOST=\$host
# Only these two are substituted, so nginx's own $variables are left untouched.
ENV NGINX_ENVSUBST_FILTER=^API_
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /src/dist/frontend/browser /usr/share/nginx/html
# Unprivileged: nginx listens on 8080 and writes only to /tmp-backed paths.
RUN sed -i -E -e 's#^pid[[:space:]]+[^;]+;#pid /tmp/nginx.pid;#' -e '/^user[[:space:]]/d' /etc/nginx/nginx.conf && \
    chown -R nginx:nginx /var/cache/nginx /etc/nginx/conf.d /usr/share/nginx/html
USER nginx
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1

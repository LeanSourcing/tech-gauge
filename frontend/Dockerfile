# syntax=docker/dockerfile:1
# The frontend image (Step 53, AUD-12 V2): the built application served by nginx, which also forwards /api/ to the
# backend, as the Vite proxy does during development. Built from the repository's frontend directory:
#   docker build -t techgauge-frontend frontend
# The same build serves every environment: the application calls /api on its own address.

FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Pinned to the minor version, so that a rebuild gets its fixes but no new behaviour
FROM nginx:1.31-alpine
# The image's start script fills in the template (nginx/templates) from these and the container's DNS server
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1 \
    TECHGAUGE_BACKEND_URL=http://backend:8080
COPY nginx/templates /etc/nginx/templates
COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

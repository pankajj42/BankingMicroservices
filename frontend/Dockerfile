# syntax=docker/dockerfile:1.7
FROM node:20-alpine AS build

# Receive VITE env vars as build-time arguments so they are baked into the SPA bundle
ARG VITE_GATEWAY_BASE_URL=http://localhost:8080
ARG VITE_MOCK_BASE_URL=http://localhost:8090
ENV VITE_GATEWAY_BASE_URL=$VITE_GATEWAY_BASE_URL
ENV VITE_MOCK_BASE_URL=$VITE_MOCK_BASE_URL

WORKDIR /app
COPY package.json package-lock.json* ./
RUN --mount=type=cache,target=/root/.npm sh -c "if [ -f package-lock.json ]; then npm ci; else npm install; fi"

COPY . .
RUN npm run build

FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80


# syntax=docker/dockerfile:1
# Frontend React (Vite) : build Node puis fichiers statiques servis par nginx.

# --- Étape 1 : build ---
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
# Les variables VITE_* sont figées dans le bundle au moment du build.
# VITE_API_URL est l'URL du backend telle que vue par le NAVIGATEUR (pas par le conteneur).
ARG VITE_API_URL=http://localhost:8081
ARG VITE_USE_MOCK=false
ENV VITE_API_URL=$VITE_API_URL \
    VITE_USE_MOCK=$VITE_USE_MOCK
RUN npm run build

# --- Étape 2 : service statique ---
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

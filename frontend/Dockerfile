# Etapa 1: build do React (gera arquivos estáticos em /app/dist).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json* ./
# npm ci exige package-lock.json; se ele ainda não existir (primeiro uso), cai para npm install.
RUN if [ -f package-lock.json ]; then npm ci; else npm install; fi
COPY . .
RUN npm run build

# Etapa 2: Nginx serve o frontend E atua como gateway (/api/** → microsserviços).
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

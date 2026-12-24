FROM node:26-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build \
 # pre-compress once here so nginx serves .gz files (gzip_static) instead of compressing on every request
 && find dist/ecommerce-ui/browser -type f \( -name '*.js' -o -name '*.css' -o -name '*.html' -o -name '*.svg' \
      -o -name '*.webmanifest' -o -name '*.txt' -o -name '*.ico' -o -name '*.json' \) -size +512c -exec gzip -9 -k -n {} \;

FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/security-headers.conf
COPY --chmod=755 docker-entrypoint.d/15-trusted-proxies.sh /docker-entrypoint.d/15-trusted-proxies.sh
COPY --from=build /app/dist/ecommerce-ui/browser /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=3s --retries=3 CMD wget -q --spider http://127.0.0.1/ || exit 1

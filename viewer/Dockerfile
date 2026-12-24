# Se construye desde la raíz del repositorio: docker build -f viewer/Dockerfile .
FROM eclipse-temurin:21.0.13.1_2-jdk-noble AS core
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY data/build.gradle.kts data/
COPY conformance/build.gradle.kts conformance/
COPY server/build.gradle.kts server/
COPY catalogs catalogs
COPY core core
RUN ./gradlew --no-daemon :core:jsNodeProductionLibraryDistribution

FROM node:24.24.0-alpine3.25 AS build
WORKDIR /src
COPY viewer/package.json viewer/package-lock.json viewer/
RUN cd viewer && npm ci --ignore-scripts --no-audit --no-fund
COPY --from=core /src/core/build/dist/js/productionLibrary core/build/dist/js/productionLibrary
COPY art art
COPY viewer viewer
RUN cd viewer && npm run build

# Sube la ficha ficticia al servidor de enlaces y termina.
FROM node:24.24.0-alpine3.25 AS demo
# Parches del sistema. npm y yarn vienen en la imagen base y aquí no se usan.
RUN apk upgrade --no-cache \
  && rm -rf /usr/local/lib/node_modules /opt/yarn-* \
    /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack /usr/local/bin/yarn /usr/local/bin/yarnpkg
WORKDIR /src/viewer
COPY --from=core /src/core/build/dist/js/productionLibrary ../core/build/dist/js/productionLibrary
COPY viewer/scripts scripts
USER node
HEALTHCHECK NONE
CMD ["node", "scripts/demo-link.ts"]

FROM nginxinc/nginx-unprivileged:1.31.7-alpine-slim
# Parches del sistema publicados después de la imagen base.
USER root
RUN apk upgrade --no-cache
USER 101
COPY viewer/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/viewer/dist /usr/share/nginx/html
EXPOSE 8081
HEALTHCHECK --interval=10s --timeout=3s --retries=5 CMD ["wget", "-q", "--spider", "http://127.0.0.1:8081/"]

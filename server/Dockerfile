# Se construye desde la raíz del repositorio: docker build -f server/Dockerfile .
FROM eclipse-temurin:21.0.13.1_2-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY core/build.gradle.kts core/
COPY data/build.gradle.kts data/
COPY conformance/build.gradle.kts conformance/
COPY server server
RUN ./gradlew --no-daemon :server:installDist

FROM eclipse-temurin:21.0.13.1_2-jre-noble
# Parches del sistema publicados después de la imagen base.
RUN apt-get update && apt-get upgrade -y --no-install-recommends && rm -rf /var/lib/apt/lists/* \
  && useradd --system --uid 10001 --no-create-home chasqui
COPY --from=build /src/server/build/install/server /app
USER 10001
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70"
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=5 \
  CMD ["curl", "-fsS", "-o", "/dev/null", "http://127.0.0.1:8080/health"]
CMD ["/app/bin/server"]

# ---- Stage 1: build ----
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml ./
COPY shared/pom.xml shared/
COPY services/auth-service/pom.xml services/auth-service/
RUN mvn -B -pl services/auth-service -am dependency:go-offline -DskipTests || true
COPY shared/src shared/src
COPY services/auth-service/src services/auth-service/src
RUN mvn -B -pl shared,services/auth-service -am clean package -DskipTests

# ---- Stage 2: runtime ----
FROM eclipse-temurin:17-jre
ARG APP_NAME=auth-service
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"
ENV SPRING_PROFILES_ACTIVE=prod
RUN groupadd -r wordbuddy && useradd -r -g wordbuddy wordbuddy \
    && mkdir -p /app /data/logs /app/config \
    && chown -R wordbuddy:wordbuddy /app /data
WORKDIR /app
COPY --from=builder /build/services/auth-service/target/wordbuddy-auth-service.jar /app/app.jar
USER wordbuddy
EXPOSE 8010
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8010/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]

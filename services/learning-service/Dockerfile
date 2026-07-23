# ---- Stage 1: build ----
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml ./
COPY shared/pom.xml shared/
COPY services/learning-service/pom.xml services/learning-service/
RUN mvn -B -pl services/learning-service -am dependency:go-offline -DskipTests || true
COPY shared/src shared/src
COPY services/learning-service/src services/learning-service/src
RUN mvn -B -pl shared,services/learning-service -am clean package -DskipTests

# ---- Stage 2: runtime ----
FROM eclipse-temurin:17-jre
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"
ENV SPRING_PROFILES_ACTIVE=prod
RUN groupadd -r wordbuddy && useradd -r -g wordbuddy wordbuddy \
    && mkdir -p /app /data/logs /app/config \
    && chown -R wordbuddy:wordbuddy /app /data
WORKDIR /app
COPY --from=builder /build/services/learning-service/target/wordbuddy-learning-service.jar /app/app.jar
USER wordbuddy
EXPOSE 8020
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8020/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]

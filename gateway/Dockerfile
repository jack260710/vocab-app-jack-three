# ---- Stage 1: build ----
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml ./
COPY shared/pom.xml shared/
COPY gateway/pom.xml gateway/
# 仅复制构建 gateway 所需的父/兄弟 POM 占位（实际依赖从私服/缓存解析）
RUN mvn -B -pl gateway -am dependency:go-offline -DskipTests || true
COPY gateway/src gateway/src
COPY shared/src shared/src
RUN mvn -B -pl shared,gateway -am clean package -DskipTests

# ---- Stage 2: runtime ----
FROM eclipse-temurin:17-jre
ARG APP_NAME=wordbuddy-gateway
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"
ENV SPRING_PROFILES_ACTIVE=prod
RUN groupadd -r wordbuddy && useradd -r -g wordbuddy wordbuddy \
    && mkdir -p /app /data/logs /app/config \
    && chown -R wordbuddy:wordbuddy /app /data
WORKDIR /app
COPY --from=builder /build/gateway/target/wordbuddy-gateway.jar /app/app.jar
USER wordbuddy
EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8000/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]

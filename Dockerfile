# ============================================================
# 医疗系统 Dockerfile（实验七 容器化部署）
# 两阶段构建：构建阶段用 Maven + JDK17 打 jar，运行阶段只保留 JRE 与产物，
# 最终镜像不含源码、Maven 缓存与编译中间件，体积更小、攻击面更少。
# ============================================================

# ---------- 阶段一：构建 ----------
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build

# 先只拷 pom，利用 Docker 层缓存，依赖不变时无需重复下载
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# 再拷源码并打包（跳过测试，测试在 CI 阶段的 mvn test 中执行）
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---------- 阶段二：运行 ----------
FROM eclipse-temurin:17-jre-jammy

LABEL maintainer="田明 <2023400662>" \
      description="医疗系统后端服务（挂号/处方/缓存/AI）"

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC"

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r med && useradd -r -g med med

WORKDIR /app
RUN mkdir -p /app/uploads /app/logs && chown -R med:med /app

COPY --from=build /build/target/medical-system-0.0.1-SNAPSHOT.jar /app/app.jar

USER med
EXPOSE 8081

# 健康检查：容器内可以直接读 actuator，编排系统据此判断是否就绪
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD curl -fs http://localhost:8081/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Duser.timezone=Asia/Shanghai -jar /app/app.jar --spring.profiles.active=docker"]

# Build context: backend/ (see compose.yaml), so the shared sms-platform library is visible.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY sms-platform/pom.xml sms-platform/pom.xml
COPY sms-platform/src sms-platform/src
RUN mvn -B -q -DskipTests -f sms-platform/pom.xml install
COPY course-service/pom.xml course-service/pom.xml
COPY course-service/src course-service/src
RUN mvn -B -DskipTests -f course-service/pom.xml package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /workspace/course-service/target/*.jar app.jar
# Run as an unprivileged user, not root (least privilege). The app only reads app.jar and
# writes temporary files to /tmp, which every user can write to.
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app --no-create-home app
USER app
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl
RUN addgroup -S rtb && adduser -S rtb -G rtb
USER rtb
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080 8081
ENV JAVA_OPTS="-XX:+UseZGC -Xms256m -Xmx512m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp/heap.hprof"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

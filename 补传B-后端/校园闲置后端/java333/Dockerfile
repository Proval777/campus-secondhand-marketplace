FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S -g 10001 campus && adduser -S -D -H -u 10001 -G campus campus \
    && mkdir -p /var/lib/campus && chown campus:campus /var/lib/campus
WORKDIR /app
COPY --from=build /build/target/campus-market-0.1.0.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml /app/pom.xml
RUN mvn -N install -DskipTests -B
COPY api-gateway/pom.xml /app/api-gateway/pom.xml
RUN mvn -f /app/api-gateway/pom.xml dependency:go-offline -B
COPY api-gateway/src /app/api-gateway/src
RUN mvn -f /app/api-gateway/pom.xml package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache wget
COPY --from=build /app/api-gateway/target/*.jar app.jar
EXPOSE 8080
ENV JAVA_OPTS="-XX:+UseContainerSupport -Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

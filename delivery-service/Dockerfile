FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml /app/pom.xml
RUN mvn -N install -DskipTests -B
COPY delivery-service/pom.xml /app/delivery-service/pom.xml
RUN mvn -f /app/delivery-service/pom.xml dependency:go-offline -B
COPY delivery-service/src /app/delivery-service/src
RUN mvn -f /app/delivery-service/pom.xml package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache wget
COPY --from=build /app/delivery-service/target/*.jar app.jar
EXPOSE 8086
ENV JAVA_OPTS="-XX:+UseContainerSupport -Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

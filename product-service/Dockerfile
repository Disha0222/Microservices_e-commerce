FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml /app/pom.xml
RUN mvn -N install -DskipTests -B
COPY product-service/pom.xml /app/product-service/pom.xml
RUN mvn -f /app/product-service/pom.xml dependency:go-offline -B
COPY product-service/src /app/product-service/src
RUN mvn -f /app/product-service/pom.xml package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache wget
COPY --from=build /app/product-service/target/*.jar app.jar
EXPOSE 8082
ENV JAVA_OPTS="-XX:+UseContainerSupport -Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

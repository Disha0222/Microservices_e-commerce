FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml /app/pom.xml
RUN mvn -N install -DskipTests -B
COPY eureka-server/pom.xml /app/eureka-server/pom.xml
RUN mvn -f /app/eureka-server/pom.xml dependency:go-offline -B
COPY eureka-server/src /app/eureka-server/src
RUN mvn -f /app/eureka-server/pom.xml package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache wget
COPY --from=build /app/eureka-server/target/*.jar app.jar
EXPOSE 8761
ENV JAVA_OPTS="-XX:+UseContainerSupport -Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

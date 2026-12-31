# Only for hosting. On the laptop, start.cmd starts the gateway without a container.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline   # a layer of its own, so a change in the code does not download everything again
COPY src src
RUN mvn -q package -DskipTests

# The finished image has only Java and our program, without Maven and without the source code.
FROM eclipse-temurin:21-jre
COPY --from=build /app/target/*.jar app.jar
USER nobody
CMD ["java", "-jar", "app.jar"]

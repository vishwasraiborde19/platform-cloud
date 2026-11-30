FROM eclipse-temurin:25-jre-alpine
LABEL authors="vishwas"
COPY target/platform-config-server.jar platform-config-server.jar
ENTRYPOINT ["java","-jar", "platform-config-server.jar"]
EXPOSE 9001
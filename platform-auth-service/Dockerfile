FROM openjdk:17-alpine
LABEL authors="vishwas"
COPY target/platform-auth-service.jar platform-auth-service.jar
ENTRYPOINT ["java","-jar", "platform-auth-service.jar"]
EXPOSE 9200

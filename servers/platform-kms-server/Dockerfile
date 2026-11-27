FROM openjdk:17-alpine
LABEL authors="vishwas"
COPY target/platform-kms-server.jar platform-kms-server.jar
VOLUME /data
ENTRYPOINT ["java","-jar", "platform-kms-server.jar"]
EXPOSE 9300

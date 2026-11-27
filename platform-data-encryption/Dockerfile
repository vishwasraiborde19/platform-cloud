FROM openjdk:17-alpine
LABEL authors="vishwas"
COPY target/platform-data-encryption.jar platform-data-encryption.jar
VOLUME /data
ENTRYPOINT ["java","-jar", "platform-data-encryption.jar"]
EXPOSE 9300

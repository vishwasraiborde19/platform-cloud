FROM eclipse-temurin:25-jre-alpine
LABEL authors="vishwas"
COPY target/platform-compaction-service.jar platform-compaction-service.jar
ENTRYPOINT ["java","-jar", "platform-compaction-service.jar"]
EXPOSE 9400

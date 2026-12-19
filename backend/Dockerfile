FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sh mvnw -B -q dependency:go-offline
COPY src/ src/
RUN sh mvnw -B -q package -DskipTests -Dspotless.check.skip=true -Djacoco.skip=true \
    && java -Djarmode=tools -jar target/subdoc-api-*.jar extract \
       --application-filename application.jar --destination /application

FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a
WORKDIR /application
COPY --from=build /application/ ./
ENV SPRING_PROFILES_ACTIVE=prod
RUN SPRING_PROFILES_ACTIVE=prod,cds \
    FIRESTORE_EMULATOR_HOST=localhost:1 FIREBASE_AUTH_EMULATOR_HOST=localhost:1 \
    GOOGLE_CLOUD_PROJECT=cds-training APP_AUTH_ALLOWED_EMAIL_DOMAINS=cds.invalid \
    java -XX:MaxRAMPercentage=75 -XX:ArchiveClassesAtExit=application.jsa \
    -Dspring.context.exit=onRefresh \
    -jar application.jar
RUN useradd --system --uid 10001 app
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:SharedArchiveFile=application.jsa", "-jar", "application.jar"]

FROM eclipse-temurin:21-jdk@sha256:f9bf7e9fe2f9bc4657537c1a7e20c768f0c3bafca41598263be4714783dd62eb AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sh mvnw -B -q dependency:go-offline
COPY src/ src/
RUN sh mvnw -B -q package -DskipTests -Dspotless.check.skip=true -Djacoco.skip=true \
    && java -Djarmode=tools -jar target/subdoc-api-*.jar extract \
       --application-filename application.jar --destination /application

FROM eclipse-temurin:21-jre@sha256:ccbad9e7cb84c27092b12c40a4143e5733e050db9c3784d84f632dcf423fb2ef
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

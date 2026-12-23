FROM amazoncorretto:21-alpine AS build
COPY . /usr/src/app/
WORKDIR /usr/src/app
COPY --chown=gradle:gradle . /home/gradle/src
WORKDIR /home/gradle/src
# Build the fat JAR, Gradle also supports shadow
# and boot JAR by default.
RUN ./gradlew buildFatJar --no-daemon

# Not Alpine: the native WebP library needs glibc, and crashes the whole server with musl when resizing images
FROM eclipse-temurin:21-jre-noble AS runtime
EXPOSE 8080:8080
# curl is used by the healthcheck. Font support is for drawing text when rendering topos: the fonts used are bundled,
# DejaVu is only a fallback
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl fontconfig fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*
RUN mkdir /app
COPY --from=build /home/gradle/src/build/libs/*.jar /app/escalaralcoiaicomtat.jar
ENTRYPOINT ["java","-jar","/app/escalaralcoiaicomtat.jar"]

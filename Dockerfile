FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY gradle gradle
COPY gradlew build.gradle.kts gradle.properties ./
COPY backend backend
RUN cat > settings.gradle.kts << 'EOF'
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.9.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "JojoCare"
include(":backend")
EOF
RUN cat > build.gradle.kts << 'EOF'
plugins {
    kotlin("jvm") version "2.0.21" apply false
    kotlin("plugin.serialization") version "2.0.21" apply false
}
EOF
RUN chmod +x gradlew && ./gradlew :backend:installDist --no-daemon

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/backend/build/install/backend /app
ENV PORT=8080
ENV APP_ENV=development
ENV DEV_RETURN_OTP=true
ENV DATA_DIR=/tmp/jojo-data
ENV UPLOAD_DIR=/tmp/jojo-data/uploads
ENV JAVA_TOOL_OPTIONS="-Xmx256m -XX:+UseSerialGC -Djava.net.preferIPv4Stack=true"
EXPOSE 8080
CMD ["./bin/backend"]

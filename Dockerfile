# Segmented Kotlin-in-Docker Runtime (Temurin 21 JDK Alpine)
# Preserves bare-metal Windows host cleanly (Zero Java / Gradle installed on host)
# WSL2 cap friendly (low footprint, strict RAM limits)

FROM eclipse-temurin:21-jdk-alpine AS builder

# Install bash & curl for gradle wrapper / build scripts
RUN apk add --no-cache bash curl

# Create non-root unprivileged app user
RUN addgroup -S trishula && adduser -S trishula -G trishula

WORKDIR /home/trishula/workspace
RUN chown -R trishula:trishula /home/trishula

USER trishula

# Install gradle or use wrapper (gradle 8.10.2 minimal)
ENV GRADLE_VERSION=8.10.2
ENV GRADLE_HOME=/home/trishula/gradle-${GRADLE_VERSION}
ENV PATH=$PATH:$GRADLE_HOME/bin
ENV GRADLE_USER_HOME=/home/trishula/.gradle
ENV GRADLE_OPTS="-Dorg.gradle.daemon=false -Dorg.gradle.jvmargs=\"-Xmx384m -XX:+UseSerialGC\""

RUN curl -fsSL https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip -o gradle.zip && \
    unzip -q gradle.zip -d /home/trishula && \
    rm gradle.zip

# Copy project definition
COPY --chown=trishula:trishula build.gradle.kts settings.gradle.kts ./
COPY --chown=trishula:trishula src ./src

# Compile and install application distribution
RUN gradle installDist --no-daemon

# --- Lightweight Production Runner Stage ---
FROM eclipse-temurin:21-jre-alpine AS runner

RUN addgroup -S trishula && adduser -S trishula -G trishula
WORKDIR /home/trishula/app

COPY --from=builder --chown=trishula:trishula /home/trishula/workspace/build/install/trishula-kotlin-microservice/ ./

USER trishula

EXPOSE 8080

ENTRYPOINT ["./bin/trishula-kotlin-microservice"]

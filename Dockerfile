# This Dockerfile supports two scenarios:
# 1. Building from source (default)
# 2. Using a pre-built JAR (when JAR_FILE is provided)

# Stage 1: Build the application (if no JAR_FILE is provided)
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Copy pom.xml first to leverage Docker cache
COPY pom.xml .
# Download dependencies (separate layer for caching)
RUN mvn dependency:go-offline -B

# Copy source code
COPY src ./src

# Build the application
RUN mvn clean package -DskipTests

# Stage 2: Extract layers for better caching
FROM eclipse-temurin:21-jre-alpine AS layers
WORKDIR /extract

# Use pre-built JAR if provided, otherwise use the one built in the previous stage
ARG JAR_FILE
COPY ${JAR_FILE:-/build/target/*.jar} app.jar
# Extract layers from Spring Boot fat JAR
RUN java -Djarmode=layertools -jar app.jar extract

# Stage 3: Final runtime image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Create a non-root user to run the application
RUN addgroup --system appuser && \
    adduser --system --no-create-home --ingroup appuser appuser

# Set timezone
ENV TZ=Europe/Prague
RUN apk add --no-cache tzdata && \
    ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && \
    echo $TZ > /etc/timezone

# Install networking tools for DNS resolution and connectivity testing
RUN apk add --no-cache bind-tools iputils curl netcat-openbsd

# Create logs directory with proper permissions
RUN mkdir -p /app/logs && \
    chown -R appuser:appuser /app/logs && \
    chmod 755 /app/logs

# Copy mail connectivity check script
COPY mail-check.sh /app/
RUN chmod +x /app/mail-check.sh

# Copy layers from the extract stage in order of least frequently changed
COPY --from=layers /extract/dependencies/ ./
COPY --from=layers /extract/spring-boot-loader/ ./
COPY --from=layers /extract/snapshot-dependencies/ ./
COPY --from=layers /extract/application/ ./

# Set permissions
RUN chown -R appuser:appuser /app
USER appuser

# Set JVM options for containers
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom"

# Health check
HEALTHCHECK --interval=60s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -q -O /dev/null http://localhost:10583/actuator/health || exit 1

# Run the application with mail check
ENTRYPOINT /app/mail-check.sh && exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher 
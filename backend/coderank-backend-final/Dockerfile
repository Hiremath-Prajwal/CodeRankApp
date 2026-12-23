# =====================================================
# Stage 1: Build the application
# =====================================================
FROM maven:3.9.5-eclipse-temurin-21 AS builder

WORKDIR /app

# Copy pom.xml first — allows Docker to cache dependencies
# if only source code changes (not pom.xml)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build the jar
COPY src ./src
RUN mvn package -DskipTests

# =====================================================
# Stage 2: Run the application
# =====================================================
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Create a non-root user for security
RUN addgroup -S coderank && adduser -S coderank -G coderank

# Copy the built jar from Stage 1
COPY --from=builder /app/target/*.jar app.jar

# Create logs directory with correct ownership
RUN mkdir -p /app/logs && chown coderank:coderank /app/logs

# Switch to non-root user
USER coderank

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]

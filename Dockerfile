FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY naval/ .
RUN mkdir -p out && javac -d out src/*.java
EXPOSE 8080
CMD ["java", "-cp", "out:lib/*", "App"]

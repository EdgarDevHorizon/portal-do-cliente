# Imagem da API do Portal QWERTY (Spring Boot, Java 21).
# Build:  docker build -t qwerty-portal-api backend
# Etapa 1: compila o jar com o Maven wrapper (os testes rodam fora daqui: ./mvnw test).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q -DskipTests package && cp target/portal-backend-*.jar /app.jar

# Etapa 2: so o JRE e o jar, rodando sem root.
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --home-dir /app portal \
    && mkdir -p /app/storage && chown -R portal /app
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
USER portal
ENV SPRING_PROFILES_ACTIVE=prod \
    STORAGE_LOCAL_ROOT=/app/storage \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
# Arquivos dos entregaveis (imagens e videos): monte um volume aqui.
VOLUME /app/storage
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

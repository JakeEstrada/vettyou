FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
RUN apt-get update && apt-get install -y --no-install-recommends curl \
	&& rm -rf /var/lib/apt/lists/*
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/backend-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
# Heap is a share of the container limit, so a 512 MB cap and a larger pod use the same image.
# Serial GC, a smaller code cache, and a 512 KB stack. Percentages follow the container memory limit.
ENV MALLOC_ARENA_MAX=2
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=50 -XX:InitialRAMPercentage=20 -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=48m -XX:MaxDirectMemorySize=32m -Xss512k -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
# One image. VETTYOU_ROLE=all runs the API and the jobs in this process.
# api enqueues. worker claims resume and document kinds.
# resume, documents, embeddings, mail, analytics, and eval each claim one workload.
CMD ["java", "-jar", "app.jar"]

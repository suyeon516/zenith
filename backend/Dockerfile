# Render 배포용. 노트북에서 개발할 때는 필요 없다.

# 1단계: 소스를 빌드해 실행 파일(jar)을 만든다.
FROM gradle:8.14.3-jdk21 AS build
WORKDIR /app
COPY build.gradle settings.gradle ./
COPY src ./src
RUN gradle bootJar --no-daemon

# 2단계: 실행에 필요한 것만 담는다.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
# 무료 서버의 메모리(512MB)를 넘으면 서버가 강제로 꺼지므로 사용량을 제한한다.
ENV JAVA_TOOL_OPTIONS="-Xmx220m -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:ReservedCodeCacheSize=48m"
CMD ["java", "-jar", "app.jar"]

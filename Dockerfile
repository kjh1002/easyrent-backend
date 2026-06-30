FROM eclipse-temurin:21-jre
# 서버 OS가 UTC라도 앱 시간(LocalDateTime.now())은 한국시간으로 고정
ENV TZ=Asia/Seoul
COPY *.jar app.jar
ENTRYPOINT ["java", "-Duser.timezone=Asia/Seoul", "-jar", "app.jar"]

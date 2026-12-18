# Spring Boot 레이어드 jar 런타임 이미지.
#
# 빌드 컨텍스트의 layers/ 는 GitHub Actions 러너에서 미리 풀어둔 것이다
# (java -Djarmode=tools -jar app.jar extract --layers --launcher).
# 서버로는 바뀐 레이어만 전송하고, 여기서는 그걸 COPY 만 한다.
#
# COPY 를 4줄로 나누는 게 핵심이다. 도커는 COPY 소스의 내용 해시로 캐시를 판정하므로
# 배포마다 바뀌지 않는 dependencies(약 158MB) 는 CACHED 로 재사용되고,
# 우리 코드인 application(약 5MB) 만 새 레이어로 쌓인다.
# 변하지 않는 것부터 변하는 것 순으로 COPY 해야 캐시가 깨지지 않는다.
FROM eclipse-temurin:21-jre

# 서버 OS가 UTC라도 앱 시간(LocalDateTime.now())은 한국시간으로 고정
ENV TZ=Asia/Seoul
WORKDIR /app

COPY layers/dependencies/ ./
COPY layers/spring-boot-loader/ ./
COPY layers/snapshot-dependencies/ ./
COPY layers/application/ ./

# 레이어드로 풀어놓은 상태에서는 -jar 가 아니라 런처 클래스를 직접 실행한다.
# Boot 3.2+ 부터 로더 패키지가 org.springframework.boot.loader.launch 로 바뀌었고,
# 이 프로젝트(Boot 4.0.10) jar 의 MANIFEST Main-Class 도 아래와 동일함을 확인했다.
ENTRYPOINT ["java", "-Duser.timezone=Asia/Seoul", "org.springframework.boot.loader.launch.JarLauncher"]

package com.easyrent.backend.global.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Firebase Admin SDK 초기화 설정 */
@Configuration
@Slf4j
public class FirebaseConfig {

  @PostConstruct
  public void initialize() {
    try {
      InputStream credentialsStream = null;

      // 1단계: classpath (jar 내부)에서 찾기
      ClassPathResource resource = new ClassPathResource("firebase-service-account.json");
      if (resource.exists()) {
        log.info("📂 Firebase 키 파일 위치 (classpath): {}", resource.getDescription());
        credentialsStream = resource.getInputStream();
      } else {
        // 2단계: 외부 파일에서 찾기 (Docker 컨테이너 환경)
        String externalPath = "/firebase-service-account.json";
        java.io.File externalFile = new java.io.File(externalPath);

        if (externalFile.exists()) {
          log.info("📂 Firebase 키 파일 위치 (external): {}", externalPath);
          credentialsStream = new FileInputStream(externalFile);
        } else {
          log.warn("❌ Firebase 서비스 계정 키 파일을 찾을 수 없습니다.");
          log.warn("  - Classpath: {}", resource.getDescription());
          log.warn("  - External: {}", externalPath);
          log.warn("FCM 푸시 알림이 비활성화됩니다.");
          return;
        }
      }

      FirebaseOptions options =
          FirebaseOptions.builder()
              .setCredentials(GoogleCredentials.fromStream(credentialsStream))
              .build();

      if (FirebaseApp.getApps().isEmpty()) {
        FirebaseApp.initializeApp(options);
        log.info("✅ Firebase Admin SDK 초기화 완료");
      } else {
        log.info("ℹ️ Firebase Admin SDK 이미 초기화됨");
      }

      if (credentialsStream != null) {
        credentialsStream.close();
      }
    } catch (IOException e) {
      log.error("❌ Firebase Admin SDK 초기화 실패 (IOException)", e);
      log.error("파일 경로 확인 필요:");
      log.error("  - src/main/resources/firebase-service-account.json (빌드 시 jar에 포함)");
      log.error("  - /firebase-service-account.json (Docker 컨테이너 루트)");
    } catch (Exception e) {
      log.error("❌ Firebase Admin SDK 초기화 중 예상치 못한 에러", e);
    }
  }
}

package com.easyrent.backend.domain.v1.user;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 앱 기동 시 사용자 데이터가 없으면 기본 사용자(관리자, 테스트 유저) 생성 */
@Component
@RequiredArgsConstructor
public class UserInitializer {

  private final UserRepository userRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (userRepository.count() > 0) {
      return;
    }

    userRepository.saveAll(
        List.of(
            // 관리자 계정 (admin SPA의 로그인 페이로드와 매칭: provider=KAKAO, providerId=admin_kakao_dev)
            User.builder()
                .email("admin@easyrent.local")
                .name("관리자")
                .phone("010-0000-0000")
                .birthDate(LocalDate.of(1990, 1, 1))
                .provider("KAKAO")
                .providerId("admin_kakao_dev")
                .role("ADMIN")
                .signupCompleted(true)
                .build(),
            // 테스트 유저 1
            User.builder()
                .email("user@easyrent.local")
                .name("김철수")
                .phone("010-1234-5678")
                .birthDate(LocalDate.of(1995, 5, 5))
                .provider("KAKAO")
                .providerId("kakao_123456789")
                .referralCode("TESTCODE1")
                .build(),
            // 테스트 유저 2 (피추천인)
            User.builder()
                .email("user2@easyrent.local")
                .name("이영희")
                .phone("010-9876-5432")
                .birthDate(LocalDate.of(1998, 8, 8))
                .provider("NAVER")
                .providerId("naver_987654321")
                .build()));
  }
}

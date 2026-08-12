package com.easyrent.backend.domain.v1.admin;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import java.security.SecureRandom;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 최초 부팅 시 SUPER_ADMIN 계정이 하나도 없으면 시드한다. admin.bootstrap.password 설정이 있으면 그 값을, 없으면 랜덤 생성 후 WARN 로그로
 * 1회 노출한다(로그인 후 즉시 변경 권장).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

  private final AdminAccountRepository repository;
  private final PasswordEncoder passwordEncoder;

  @Value("${admin.bootstrap.username:superadmin}")
  private String bootstrapUsername;

  @Value("${admin.bootstrap.password:}")
  private String bootstrapPassword;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (repository.count() > 0) {
      return;
    }
    boolean generated = bootstrapPassword == null || bootstrapPassword.isBlank();
    String password = generated ? randomPassword() : bootstrapPassword;
    repository.save(
        AdminAccount.builder()
            .username(bootstrapUsername)
            .password(passwordEncoder.encode(password))
            .name("최고관리자")
            .role(AdminRole.SUPER_ADMIN)
            .build());

    log.warn("============================================================");
    if (generated) {
      log.warn("[AdminBootstrap] 최초 SUPER_ADMIN 생성");
      log.warn("[AdminBootstrap]   username = {}", bootstrapUsername);
      log.warn("[AdminBootstrap]   password = {}  (랜덤 생성 — 로그인 후 즉시 변경)", password);
    } else {
      log.warn("[AdminBootstrap] 최초 SUPER_ADMIN 생성 username={} (설정 비밀번호)", bootstrapUsername);
    }
    log.warn("============================================================");
  }

  private static String randomPassword() {
    String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%";
    SecureRandom r = new SecureRandom();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 16; i++) {
      sb.append(chars.charAt(r.nextInt(chars.length())));
    }
    return sb.toString();
  }
}

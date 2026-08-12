package com.easyrent.backend.domain.v1.notification.repository;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.entity.NotificationTemplate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 알림 템플릿 레포지토리 */
public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, Long> {

  /** 템플릿 코드로 활성화된 템플릿 조회 */
  Optional<NotificationTemplate> findByTemplateCodeAndIsActiveTrue(String templateCode);

  /** 템플릿 코드로 조회 (활성/비활성 무관) — Initializer 업서트용 */
  Optional<NotificationTemplate> findByTemplateCode(String templateCode);

  /** 알림 타입으로 템플릿 목록 조회 */
  List<NotificationTemplate> findByNotificationType(NotificationType type);

  /** 템플릿 코드 존재 여부 확인 */
  boolean existsByTemplateCode(String templateCode);

  /** 전체 템플릿 목록 조회 (페이징) */
  Page<NotificationTemplate> findAll(Pageable pageable);
}

package com.easyrent.backend.domain.v1.admin.repository;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** 관리자 감사 로그 저장소. */
public interface AdminLogRepository extends JpaRepository<AdminLog, Long> {

  Page<AdminLog> findByAdminUserIdOrderByCreatedAtDesc(Long adminUserId, Pageable pageable);

  Page<AdminLog> findByActionTypeOrderByCreatedAtDesc(String actionType, Pageable pageable);

  List<AdminLog> findByIdIn(List<Long> ids);

  @Modifying
  @Query("UPDATE AdminLog l SET l.isRead = true WHERE l.id IN :ids")
  void markAsReadByIds(List<Long> ids);

  @Modifying
  @Query("UPDATE AdminLog l SET l.isRead = true")
  void markAllAsRead();
}

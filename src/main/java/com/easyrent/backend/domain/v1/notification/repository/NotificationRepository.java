package com.easyrent.backend.domain.v1.notification.repository;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

  Page<Notification> findByUserIdOrderBySentAtDesc(Long userId, Pageable pageable);

  @Query(
      "SELECT n FROM Notification n WHERE n.user.id = :userId "
          + "AND (:isRead IS NULL OR n.isRead = :isRead) "
          + "ORDER BY n.sentAt DESC")
  Page<Notification> findByUserIdAndIsRead(
      @Param("userId") Long userId, @Param("isRead") Boolean isRead, Pageable pageable);

  long countByUserIdAndIsReadFalse(Long userId);

  @Modifying
  @Query(
      "UPDATE Notification n SET n.isRead = true, n.readAt = CURRENT_TIMESTAMP WHERE n.user.id = :userId")
  int markAllAsReadByUserId(@Param("userId") Long userId);

  void deleteByUser_Id(Long userId);
}

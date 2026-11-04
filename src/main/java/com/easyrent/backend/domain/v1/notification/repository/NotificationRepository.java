package com.easyrent.backend.domain.v1.notification.repository;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import java.time.LocalDateTime;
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
          + "AND n.sentAt >= :since "
          + "ORDER BY n.sentAt DESC")
  Page<Notification> findByUserIdAndIsRead(
      @Param("userId") Long userId,
      @Param("isRead") Boolean isRead,
      @Param("since") LocalDateTime since,
      Pageable pageable);

  long countByUserIdAndIsReadFalseAndSentAtGreaterThanEqual(Long userId, LocalDateTime since);

  @Modifying
  @Query(
      "DELETE FROM Notification n WHERE n.sentAt < :cutoff "
          + "OR (n.sentAt IS NULL AND n.createdAt < :cutoff)")
  int deleteOlderThan(@Param("cutoff") LocalDateTime cutoff);

  @Modifying
  @Query("UPDATE Notification n SET n.isRead = true, n.readAt = :now WHERE n.user.id = :userId")
  int markAllAsReadByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

  void deleteByUser_Id(Long userId);
}

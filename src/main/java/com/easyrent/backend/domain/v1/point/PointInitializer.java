package com.easyrent.backend.domain.v1.point;

import com.easyrent.backend.domain.v1.point.entity.Point;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.repository.PointRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@DependsOn("userInitializer")
@RequiredArgsConstructor
public class PointInitializer {

  private final PointRepository pointRepository;
  private final UserRepository userRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (pointRepository.count() > 0) {
      return;
    }

    User user = userRepository.findByEmail("seed-user@example.com").orElse(null);
    if (user == null) {
      return; // 유저가 없으면 포인트 생성 불가
    }

    pointRepository.saveAll(
        List.of(
            Point.builder()
                .user(user)
                .amount(1000)
                .balance(1000)
                .pointType(PointType.EARN)
                .description("회원가입 축하 포인트")
                .expiredAt(LocalDateTime.now().plusYears(1))
                .build(),
            Point.builder()
                .user(user)
                .amount(2000)
                .balance(2000)
                .pointType(PointType.EARN)
                .description("추천인 이벤트 적립")
                .expiredAt(LocalDateTime.now().plusMonths(6))
                .build()));

    // 유저의 포인트 잔액 업데이트 (User 엔티티에 updatePointBalance 메소드가 있다고 가정하거나, setter 사용)
    user.setPointBalance(3000);
    userRepository.save(user);
  }
}

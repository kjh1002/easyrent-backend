package com.easyrent.backend.domain.v1.point.service;

import com.easyrent.backend.domain.v1.point.dto.PointListResponse;
import com.easyrent.backend.domain.v1.point.dto.PointPageResponse;
import com.easyrent.backend.domain.v1.point.dto.PointUseRequest;
import com.easyrent.backend.domain.v1.point.dto.PointUseResponse;
import com.easyrent.backend.domain.v1.point.entity.Point;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.repository.PointRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 포인트 내역 조회, 결제 시 포인트 사용 (100원 단위) */
@Service
@RequiredArgsConstructor
public class PointService {

  private static final int POINT_UNIT = 100;

  private final PointRepository pointRepository;
  private final UserRepository userRepository;

  public PointPageResponse getPoints(Long userId, int page, int size) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    Page<Point> pointPage = pointRepository.findByUser_IdOrderByCreatedAtDesc(userId, pageable);

    List<PointListResponse> points =
        pointPage.getContent().stream()
            .map(
                p ->
                    PointListResponse.builder()
                        .id(p.getId())
                        .amount(p.getAmount())
                        .balance(p.getBalance())
                        .pointType(p.getPointType().name())
                        .description(p.getDescription())
                        .relatedPaymentId(p.getRelatedPaymentId())
                        .expiredAt(p.getExpiredAt())
                        .createdAt(p.getCreatedAt())
                        .build())
            .toList();

    return PointPageResponse.builder()
        .balance(user.getPointBalance())
        .points(points)
        .totalPages(pointPage.getTotalPages())
        .totalElements(pointPage.getTotalElements())
        .currentPage(pointPage.getNumber())
        .build();
  }

  @Transactional
  public PointUseResponse usePoints(Long userId, PointUseRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    if (user.getPointBalance() < request.getAmount()) {
      throw new CustomException(
          ErrorCode.INSUFFICIENT_POINTS,
          java.util.Map.of(
              "currentBalance", user.getPointBalance(),
              "requestedAmount", request.getAmount()));
    }

    if (request.getAmount() % POINT_UNIT != 0) {
      throw new CustomException(ErrorCode.INVALID_POINT_AMOUNT);
    }

    int newBalance = user.getPointBalance() - request.getAmount();
    user.setPointBalance(newBalance);
    userRepository.save(user);

    Point point =
        pointRepository.save(
            Point.builder()
                .user(user)
                .amount(-request.getAmount())
                .balance(newBalance)
                .pointType(PointType.USE)
                .description("결제 시 포인트 사용")
                .relatedPaymentId(request.getPaymentId())
                .build());

    return PointUseResponse.builder()
        .message("포인트가 사용되었습니다.")
        .usedAmount(request.getAmount())
        .newBalance(newBalance)
        .pointId(point.getId())
        .build();
  }

  /** 포인트 적립 (신규 가입 등): 유저 잔액 증가 + Point EARN 내역 저장 */
  @Transactional
  public void addPoints(Long userId, int amount, PointType pointType, String description) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    int newBalance = user.getPointBalance() + amount;
    user.setPointBalance(newBalance);
    userRepository.save(user);
    pointRepository.save(
        Point.builder()
            .user(user)
            .amount(amount)
            .balance(newBalance)
            .pointType(pointType)
            .description(description != null ? description : "포인트 적립")
            .build());
  }
}

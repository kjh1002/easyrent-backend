package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminCouponCreateRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminCouponIssueRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminCouponUpdateRequest;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 쿠폰 CRUD, 사용자별 쿠폰 발급, AdminLog 기록 */
@Service
@RequiredArgsConstructor
public class AdminCouponService {

  private final CouponRepository couponRepository;
  private final AdminLogService adminLogService;
  private final UserCouponRepository userCouponRepository;
  private final UserRepository userRepository;

  @Transactional
  public Coupon createCoupon(AdminCouponCreateRequest request) {
    if (couponRepository.existsByCouponCode(request.getCouponCode())) {
      throw new CustomException(ErrorCode.COUPON_CODE_ALREADY_EXISTS);
    }

    Coupon coupon =
        Coupon.builder()
            .couponCode(request.getCouponCode())
            .couponName(request.getCouponName())
            .discountType(request.getDiscountType())
            .discountValue(request.getDiscountValue())
            .maxDiscountAmount(request.getMaxDiscountAmount())
            .minOrderAmount(request.getMinOrderAmount())
            .validFrom(request.getValidFrom())
            .validUntil(request.getValidUntil())
            .usageLimit(request.getUsageLimit())
            .isActive(request.getIsActive())
            .iconName(request.getIconName())
            .build();

    Coupon saved = couponRepository.save(coupon);
    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.COUPON_CREATE,
        "COUPON",
        saved.getId(),
        "쿠폰 생성: " + saved.getCouponCode(),
        Map.of("couponCode", saved.getCouponCode(), "couponName", saved.getCouponName()));
    return saved;
  }

  public Page<Coupon> getCoupons(int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    return couponRepository.findAll(pageable);
  }

  public Coupon getCoupon(Long couponId) {
    return couponRepository
        .findById(couponId)
        .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));
  }

  @Transactional
  public Coupon updateCoupon(Long couponId, AdminCouponUpdateRequest request) {
    Coupon coupon =
        couponRepository
            .findById(couponId)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    if (request.getCouponName() != null) {
      coupon.setCouponName(request.getCouponName());
    }
    if (request.getIsActive() != null) {
      coupon.setIsActive(request.getIsActive());
    }
    if (request.getIconName() != null) {
      coupon.setIconName(request.getIconName());
    }
    Coupon saved = couponRepository.save(coupon);
    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.COUPON_UPDATE,
        "COUPON",
        couponId,
        "쿠폰 수정: " + saved.getCouponCode(),
        Map.of("couponName", request.getCouponName(), "isActive", request.getIsActive()));
    return saved;
  }

  @Transactional
  public Map<String, Object> issueCoupon(Long couponId, AdminCouponIssueRequest request) {
    Coupon coupon =
        couponRepository
            .findById(couponId)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    List<Long> issuedUsers = new ArrayList<>();
    List<Long> alreadyIssuedUsers = new ArrayList<>();

    for (Long userId : request.getUserIds()) {
      User user = userRepository.findByIdAndDeletedFalse(userId).orElse(null);
      if (user == null) {
        continue;
      }
      if (userCouponRepository.existsByUserIdAndCouponId(userId, couponId)) {
        alreadyIssuedUsers.add(userId);
        continue;
      }

      LocalDateTime validUntil =
          coupon.getValidUntil() != null
              ? coupon.getValidUntil()
              : LocalDateTime.now().plusYears(1);

      userCouponRepository.save(
          UserCoupon.builder().user(user).coupon(coupon).validUntil(validUntil).build());
      issuedUsers.add(userId);
    }

    if (!alreadyIssuedUsers.isEmpty() && issuedUsers.isEmpty()) {
      throw new CustomException(
          ErrorCode.COUPON_ALREADY_USED, Map.of("alreadyIssuedUsers", alreadyIssuedUsers));
    }

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.COUPON_ISSUE,
        "COUPON",
        couponId,
        "쿠폰 발급: " + coupon.getCouponCode() + " -> " + issuedUsers.size() + "명",
        Map.of("couponId", couponId, "issuedUsers", issuedUsers));

    return Map.of(
        "message",
        "쿠폰이 발급되었습니다.",
        "couponId",
        couponId,
        "issuedCount",
        issuedUsers.size(),
        "issuedUsers",
        issuedUsers,
        "issuedAt",
        LocalDateTime.now());
  }
}

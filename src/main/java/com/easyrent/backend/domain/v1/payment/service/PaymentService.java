package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.service.CouponService;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.client.DanalPaymentClient;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalCancelRequest;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmRequest;
import com.easyrent.backend.domain.v1.payment.dto.request.PaymentFailCallbackRequest;
import com.easyrent.backend.domain.v1.payment.dto.request.PaymentPrepareRequest;
import com.easyrent.backend.domain.v1.payment.dto.request.PaymentSuccessCallbackRequest;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentCancelResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentDetailResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentFailCallbackResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentListResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentPageResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentPrepareResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentSuccessCallbackResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.ReceiptResponse;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.Refund;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundStatus;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundType;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.RefundRepository;
import com.easyrent.backend.domain.v1.point.entity.Point;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.repository.PointRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 결제 준비/콜백 처리, 결제 내역 조회, 포인트 적립/차감 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

  private static final BigDecimal FEE_RATE = new BigDecimal("0.0195");
  private static final BigDecimal VAT_RATE = new BigDecimal("0.10"); // 수수료에 부과되는 부가세율
  private static final BigDecimal MIN_AMOUNT = new BigDecimal("100");
  private static final int POINT_EARN_RATE = 100; // 수수료 100원당 1포인트 적립 (포인트는 수수료 한도 내에서만 사용/적립)
  private static final int POINT_UNIT = 100;
  // 다날 — 사용자가 결제창을 닫았을 때 내려주는 코드. 결제 시도 자체로 보지 않고 PENDING row 를 제거한다.
  private static final String DANAL_USER_CANCEL_CODE = "9999";

  @Value("${danal.merchant-id}")
  private String merchantId;

  // 선정산 결제는 별도 가맹점 ID로 결제창을 띄운다 (승인/취소도 동일 가맹점으로 처리).
  @Value("${danal.merchant-id-presettlement}")
  private String preSettlementMerchantId;

  private final PaymentRepository paymentRepository;
  private final ContractRepository contractRepository;
  private final UserRepository userRepository;
  private final PointRepository pointRepository;
  private final CouponRepository couponRepository;
  private final CouponDiscountService couponDiscountService;
  private final CouponService couponService;
  private final NotificationService notificationService;
  private final AlimTalkService alimTalkService;
  private final EncryptionService encryptionService;
  private final DanalPaymentClient danalPaymentClient;
  private final RefundRepository refundRepository;
  private final PreSettlementService preSettlementService;
  private final SecurityAuditLogger securityAuditLogger;
  private final SlackNotifier slackNotifier;
  private final TransferService transferService;

  /**
   * PG 승인 실패 알림(매출 직결 → CRITICAL).
   *
   * <p><b>금액·카드정보는 넣지 않는다.</b> 결제ID·계약ID·사유코드만 싣는다 — 채널에서 거래 금액이 보이면 안 되고, 대응에 필요한 건 "어떤 건이 왜
   * 막혔는가"뿐이다. 억제 키는 사유코드라 같은 원인의 연쇄 실패가 1건으로 묶인다.
   */
  private void notifyPaymentFailure(Payment payment, String reasonCode) {
    try {
      java.util.Map<String, String> context = new java.util.LinkedHashMap<>();
      context.put("결제ID", payment != null ? String.valueOf(payment.getId()) : "-");
      context.put(
          "계약ID",
          (payment != null && payment.getContract() != null)
              ? String.valueOf(payment.getContract().getId())
              : "-");
      context.put("사유코드", reasonCode);
      slackNotifier.send(
          AlertLevel.CRITICAL,
          "결제 실패 — PG 승인 거절",
          "PG 승인이 실패해 결제가 롤백됐습니다. 사유코드=" + reasonCode,
          context,
          "payment-fail:" + reasonCode);
    } catch (Exception ignored) {
      // 알림 실패가 결제 처리 결과를 바꾸면 안 된다.
    }
  }

  /**
   * 취소 페어링 정합성 깨짐 알림 — 빅스 예약이체는 취소됐는데 다날 취소가 실패한 상태. 결제는 유지되지만 임대인 예약이체가 빠져 있으므로, 취소 재시도(빅스 쪽은 멱등)
   * 또는 수동 대응이 필요하다. 금액·계좌정보는 싣지 않는다.
   */
  private void notifyCancelMismatch(Payment payment) {
    try {
      slackNotifier.send(
          AlertLevel.CRITICAL,
          "취소 정합성 깨짐 — 빅스만 취소됨",
          "빅스 예약이체는 취소됐으나 다날 결제취소가 실패했습니다. 결제는 유지 중이며 임대인 예약이체가 없는 상태 — 취소 재시도 또는 수동 대응 필요. 주문="
              + payment.getOrderId(),
          java.util.Map.of(
              "결제ID", String.valueOf(payment.getId()), "orderId", payment.getOrderId()),
          "cancel-mismatch:" + payment.getOrderId());
    } catch (Exception ignored) {
      // 알림 실패가 취소 처리 결과를 바꾸면 안 된다.
    }
  }

  @Transactional
  public PaymentPrepareResponse prepare(Long userId, PaymentPrepareRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    Contract contract =
        contractRepository
            .findByIdAndUserIdAndDeletedFalse(request.getContractId(), userId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    if (contract.getStatus() == ContractStatus.DRAFT) {
      throw new CustomException(ErrorCode.CONTRACT_NOT_VERIFIED);
    }

    // 이미 결제가 진행 중(SCHEDULED: 송금 대기, TRANSFERRING: 송금 중)인 계약의 중복 결제 차단.
    // 프론트 가드는 URL 직접 진입으로 우회될 수 있으므로 서버에서 최종 차단한다.
    // (PAID 는 사이클 완료 상태라 다음 회차 결제를 위해 허용)
    if (contract.getStatus() == ContractStatus.SCHEDULED
        || contract.getStatus() == ContractStatus.TRANSFERRING) {
      throw new CustomException(ErrorCode.PAYMENT_ALREADY_IN_PROGRESS);
    }

    // 월세 + 관리비 합산
    BigDecimal baseAmount =
        contract
            .getRentAmount()
            .add(
                contract.getManagementFee() != null
                    ? contract.getManagementFee()
                    : BigDecimal.ZERO);

    BigDecimal couponDiscount =
        couponDiscountService.calculateCouponDiscount(userId, request.getCouponId(), baseAmount);

    Coupon coupon =
        request.getCouponId() != null
            ? couponRepository
                .findById(request.getCouponId())
                .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND))
            : null;

    // 수수료율 결정 규칙:
    //  - FEE_DISCOUNT 쿠폰이 적용된 경우: 기본 수수료율에서 쿠폰의 할인폭(%p) 만큼 차감
    //  - 그 외: 기본 수수료율에 계약별 할인율(contract.discountRate, % 단위)을 비율 적용
    BigDecimal amountAfterCoupon = baseAmount.subtract(couponDiscount);
    BigDecimal effectiveFeeRate;
    if (coupon != null && coupon.getDiscountType() == Coupon.DiscountType.FEE_DISCOUNT) {
      BigDecimal couponReduction =
          coupon
              .getDiscountValue()
              .divide(BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP);
      effectiveFeeRate = FEE_RATE.subtract(couponReduction).max(BigDecimal.ZERO);
    } else {
      BigDecimal discountRate =
          contract.getDiscountRate() != null ? contract.getDiscountRate() : BigDecimal.ZERO;
      effectiveFeeRate =
          FEE_RATE
              .multiply(
                  BigDecimal.ONE.subtract(
                      discountRate.divide(
                          BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP)))
              .max(BigDecimal.ZERO);
    }
    BigDecimal calculatedFee =
        amountAfterCoupon.multiply(effectiveFeeRate).setScale(0, java.math.RoundingMode.DOWN);

    // 선정산 수수료: 당일/주말·공휴일·연휴 결제(영업일 없이 송금)일 때 (월세+관리비)×1.0%.
    PreSettlementService.PreSettlementInfo preSettlement =
        preSettlementService.evaluate(LocalDate.now(), contract.getNextPaymentDate());
    BigDecimal preSettlementFee =
        preSettlement.applicable()
            ? preSettlementService.calculateFee(
                contract.getRentAmount(), contract.getManagementFee())
            : BigDecimal.ZERO;

    // 당일 송금은 납부일 당일 23:30 마감 — 이후엔 당일 결제 불가.
    if (preSettlement.type() == PreSettlementService.PreSettlementType.SAME_DAY
        && preSettlementService.isSameDayCutoffPassed(LocalTime.now())) {
      throw new CustomException(ErrorCode.SAME_DAY_PAYMENT_CLOSED);
    }

    // 부가세는 (산정 수수료 + 선정산 수수료)에 부과 (소수점 버림). 포인트 사용분과 무관.
    BigDecimal vat =
        calculatedFee
            .add(preSettlementFee)
            .multiply(VAT_RATE)
            .setScale(0, java.math.RoundingMode.DOWN);

    int usePoint = request.getUsePoint() != null ? request.getUsePoint() : 0;
    if (usePoint > 0) {
      if (user.getPointBalance() < usePoint) {
        throw new CustomException(
            ErrorCode.INSUFFICIENT_POINTS,
            java.util.Map.of(
                "message",
                String.format(
                    "보유 포인트가 부족합니다. (보유: %d원, 사용 요청: %d원)", user.getPointBalance(), usePoint)));
      }
      if (usePoint % POINT_UNIT != 0) {
        throw new CustomException(ErrorCode.INVALID_POINT_AMOUNT);
      }
      if (BigDecimal.valueOf(usePoint).compareTo(calculatedFee) > 0) {
        throw new CustomException(
            ErrorCode.INVALID_POINT_AMOUNT,
            java.util.Map.of(
                "message",
                String.format("포인트는 수수료(%d원) 한도 내에서만 사용할 수 있습니다.", calculatedFee.intValue())));
      }
    }
    BigDecimal pointDiscount = BigDecimal.valueOf(usePoint);

    // 실제 부과 수수료 = 산정 수수료 - 포인트 사용분 (선정산 수수료는 포인트 대상 아님)
    BigDecimal fee = calculatedFee.subtract(pointDiscount);
    BigDecimal finalAmount = amountAfterCoupon.add(fee).add(preSettlementFee).add(vat);

    if (finalAmount.compareTo(MIN_AMOUNT) < 0) {
      throw new CustomException(ErrorCode.INVALID_POINT_AMOUNT);
    }

    String orderId =
        "ORDER-"
            + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
            + "-"
            + UUID.randomUUID().toString().substring(0, 8);

    YearMonth currentMonth = YearMonth.now();
    String orderName = currentMonth.getMonthValue() + "월 월세 결제";

    Payment payment =
        Payment.builder()
            .user(user)
            .contract(contract)
            .coupon(coupon)
            .orderId(orderId)
            .orderName(orderName)
            .baseAmount(baseAmount)
            .couponDiscount(couponDiscount)
            .pointDiscount(pointDiscount)
            .fee(fee)
            .preSettlementFee(preSettlementFee)
            .preSettlement(preSettlement.applicable())
            .finalAmount(finalAmount)
            .build();

    payment = paymentRepository.save(payment);

    return PaymentPrepareResponse.builder()
        .orderId(orderId)
        .orderName(orderName)
        .contractId(contract.getId())
        .baseAmount(baseAmount)
        .couponDiscount(couponDiscount)
        .pointDiscount(pointDiscount)
        .fee(fee)
        .preSettlementFee(preSettlementFee)
        .finalAmount(finalAmount)
        .merchantId(preSettlement.applicable() ? preSettlementMerchantId : merchantId)
        .userId(user.getEmail())
        .build();
  }

  @Transactional
  public PaymentSuccessCallbackResponse handleSuccess(PaymentSuccessCallbackRequest request) {
    Payment payment =
        paymentRepository
            .findByOrderId(request.getOrderId())
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    if (!payment.getFinalAmount().equals(request.getAmount())) {
      throw new CustomException(
          ErrorCode.AMOUNT_MISMATCH,
          java.util.Map.of(
              "expected", payment.getFinalAmount(),
              "actual", request.getAmount()));
    }

    // 이미 완료된 결제는 중복 처리 방지
    if (payment.getStatus() != PaymentStatus.PENDING) {
      return PaymentSuccessCallbackResponse.builder()
          .status("success")
          .paymentId(payment.getId())
          .message("결제가 완료되었습니다.")
          .redirect("/payments/history")
          .build();
    }

    // 결제창을 띄운 채 자정이 지나는 등, 결제 준비 시점과 승인 시점의 날짜가 다르면 승인 거절.
    // (당일/선정산 판정이 준비 시점 기준이므로 날짜가 바뀌면 그대로 승인하면 안 됨)
    if (payment.getCreatedAt() != null
        && !payment.getCreatedAt().toLocalDate().isEqual(LocalDate.now())) {
      throw new CustomException(ErrorCode.PAYMENT_DATE_CHANGED);
    }

    // 당일 송금은 납부일 당일 23:30 마감 — 결제창을 띄운 채 마감을 넘겨 승인이 들어와도 거절.
    PreSettlementService.PreSettlementInfo approvalPreSettlement =
        preSettlementService.evaluate(LocalDate.now(), payment.getContract().getNextPaymentDate());
    if (approvalPreSettlement.type() == PreSettlementService.PreSettlementType.SAME_DAY
        && preSettlementService.isSameDayCutoffPassed(LocalTime.now())) {
      throw new CustomException(ErrorCode.SAME_DAY_PAYMENT_CLOSED);
    }

    // (알림만 얹고 예외는 그대로 다시 던진다 — 기존 동작 불변.)
    try {
      // 다날 서버 승인 — 위/변조된 transactionId·amount 차단.
      // 실패 시 예외 전파로 트랜잭션 롤백 → 결제는 PENDING 으로 유지되어 재시도/fail 콜백에서 정리한다.
      danalPaymentClient.confirm(
          DanalConfirmRequest.builder()
              .method(request.getMethod())
              .transactionId(request.getTransactionId())
              .orderId(request.getOrderId())
              .amount(request.getAmount())
              .build(),
          payment.isPreSettlement());
    } catch (CustomException e) {
      notifyPaymentFailure(payment, e.getErrorCode() != null ? e.getErrorCode().name() : "UNKNOWN");
      throw e;
    } catch (RuntimeException e) {
      notifyPaymentFailure(payment, e.getClass().getSimpleName());
      throw e;
    }

    logPaymentTransition(payment, PaymentStatus.PENDING, PaymentStatus.COMPLETED, "pg_confirm");
    payment.setStatus(PaymentStatus.COMPLETED);
    payment.setPgTransactionId(request.getTransactionId());
    payment.setMethod(
        "CARD".equals(request.getMethod()) ? PaymentMethod.CARD : PaymentMethod.TRANSFER);
    payment.setApprovedAt(LocalDateTime.now());
    paymentRepository.save(payment);

    // nextPaymentDate 는 변경하지 않는다. 사이클 전이 스케줄러(ContractCycleScheduler)가
    // PAID → REGISTERED 복귀 시점에 다음 사이클 결제일로 갱신한다.
    Contract contract = payment.getContract();
    contract.setStatus(ContractStatus.SCHEDULED);
    contractRepository.save(contract);

    // 빅스 지급대행이 켜져 있으면 다날 승인과 쌍으로 임대인 예약이체(송금일 09:00)를 등록한다.
    // 등록 실패 시 다날 승인을 보상 취소하고 결제를 실패시킨다 — 둘 다 성공해야 결제 성공.
    if (transferService.isEnabled()) {
      try {
        transferService.registerReservedForPayment(payment);
      } catch (RuntimeException registerFailure) {
        try {
          danalPaymentClient.cancel(
              DanalCancelRequest.builder()
                  .method(request.getMethod())
                  .transactionId(request.getTransactionId())
                  .amount(request.getAmount())
                  .cancelReason("임대인 이체 등록 실패 — 승인 보상 취소")
                  .build(),
              payment.isPreSettlement());
        } catch (Exception danalCancelFailure) {
          // 승인은 됐는데 보상 취소까지 실패 — 다날 원장에 승인만 남는다. 수동 확인 필요.
          // (다날 클라이언트가 취소 실패 Slack 알림을 이미 보냈다.)
          log.error("다날 보상 취소 실패: orderId={}", payment.getOrderId(), danalCancelFailure);
        }
        notifyPaymentFailure(payment, "TRANSFER_REGISTER_FAILED");
        throw registerFailure;
      }
    }

    // 부과 수수료 100원당 1포인트 적립 (포인트로 수수료를 모두 차감했다면 0)
    int earnedPoints = payment.getFee() != null ? payment.getFee().intValue() / POINT_EARN_RATE : 0;
    if (earnedPoints > 0) {
      earnPoints(payment.getUser().getId(), earnedPoints, "결제 적립", payment.getId());
    }

    int usedPoint = payment.getPointDiscount().intValue();
    if (usedPoint > 0) {
      usePoints(payment.getUser().getId(), usedPoint, payment.getId());
    }

    if (payment.getCoupon() != null) {
      couponService.consume(payment.getUser().getId(), payment.getCoupon().getId(), payment);
    }

    notificationService.sendPaymentSuccessNotification(payment);
    alimTalkService.sendPaymentComplete(payment);

    return PaymentSuccessCallbackResponse.builder()
        .status("success")
        .paymentId(payment.getId())
        .message("결제가 완료되었습니다.")
        .redirect("/payments/history")
        .build();
  }

  @Transactional
  public PaymentFailCallbackResponse handleFail(PaymentFailCallbackRequest request) {
    paymentRepository
        .findByOrderId(request.getOrderId())
        .ifPresent(
            payment -> {
              if (payment.getStatus() != PaymentStatus.PENDING) {
                return;
              }
              // 사용자가 결제창을 닫은 경우 — 결제 시도 자체로 보지 않고 row 제거 + 알림 없음
              if (DANAL_USER_CANCEL_CODE.equals(request.getCode())) {
                paymentRepository.delete(payment);
                return;
              }
              // 그 외 실패(카드사 거절·한도초과 등) — 감사 추적용으로 FAILED 마킹 후 알림
              logPaymentTransition(
                  payment, PaymentStatus.PENDING, PaymentStatus.FAILED, "pg_callback_fail");
              payment.setStatus(PaymentStatus.FAILED);
              paymentRepository.save(payment);
              notificationService.sendPaymentFailNotification(payment);
              alimTalkService.sendPaymentFail(payment);
            });

    return PaymentFailCallbackResponse.builder()
        .status("fail")
        .message("결제에 실패했습니다. 다시 시도해주세요.")
        .failReason(request.getMessage())
        .build();
  }

  /**
   * 사용자 자발적 결제 취소. 다날 cancel API 호출 → Payment REFUNDED + Refund row + 포인트/쿠폰 복원.
   *
   * <p>임대인 송금 완료(transferredAt!=null) 후엔 자발적 취소 금지 — 어드민 환불 흐름 사용.
   */
  @Transactional
  public PaymentCancelResponse cancel(Long userId, Long paymentId) {
    Payment payment =
        paymentRepository
            .findByIdAndUserId(paymentId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    if (payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getTransferredAt() != null
        || payment.getCancelledAt() != null) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_CANCELABLE);
    }

    // 1) 빅스 예약이체 취소 — 반드시 다날보다 먼저. 여기서 실패하면 예외 전파로 아무것도 취소되지 않는다.
    //    다날/빅스 둘 다 성공해야 진짜 취소다.
    boolean bigsCanceled = transferService.cancelReservedForPayment(payment);

    // 2) 다날 서버 취소 — 실패 시 예외 전파로 트랜잭션 롤백
    try {
      danalPaymentClient.cancel(
          DanalCancelRequest.builder()
              .method(payment.getMethod() != null ? payment.getMethod().name() : "CARD")
              .transactionId(payment.getPgTransactionId())
              .amount(payment.getFinalAmount())
              .cancelReason("사용자 자발적 취소")
              .build(),
          payment.isPreSettlement());
    } catch (RuntimeException danalFailure) {
      // 빅스는 이미 취소됐는데 다날이 실패 — 결제는 유지되지만 임대인 예약이체가 빠진 상태.
      // 취소 재시도 시 빅스 쪽은 멱등 처리되어 다날 취소부터 이어지므로, 재시도로 해소되거나 수동 대응한다.
      if (bigsCanceled) {
        notifyCancelMismatch(payment);
      }
      throw danalFailure;
    }

    // 2) Payment 상태 전이
    LocalDateTime now = LocalDateTime.now();
    logPaymentTransition(payment, PaymentStatus.COMPLETED, PaymentStatus.CANCELED, "user_cancel");
    payment.setStatus(PaymentStatus.CANCELED);
    payment.setCancelledAt(now);
    paymentRepository.save(payment);

    // 2-1) Contract 상태 역전이: handleSuccess 가 REGISTERED→SCHEDULED 로 올렸으므로 결제 취소 시 REGISTERED 로 복귀
    Contract contract = payment.getContract();
    if (contract != null && contract.getStatus() == ContractStatus.SCHEDULED) {
      contract.setStatus(ContractStatus.REGISTERED);
    }

    // 3) Refund 이력
    Refund refund =
        Refund.builder()
            .payment(payment)
            .user(payment.getUser())
            .refundAmount(payment.getFinalAmount())
            .refundType(RefundType.FULL)
            .refundReason("사용자 자발적 취소")
            .requestedBy(userId)
            .build();
    refund.setStatus(RefundStatus.COMPLETED);
    refund = refundRepository.save(refund);

    // 4) 적립 포인트 회수 (결제 시 적립된 만큼 — 수수료 기준과 동일하게 계산)
    int earnedAtPayment =
        payment.getFee() != null ? payment.getFee().intValue() / POINT_EARN_RATE : 0;
    if (earnedAtPayment > 0) {
      revokeEarnedPoints(payment.getUser().getId(), earnedAtPayment, payment.getId());
    }

    // 5) 사용 포인트 복원
    int usedPoint = payment.getPointDiscount().intValue();
    if (usedPoint > 0) {
      restoreUsedPoints(payment.getUser().getId(), usedPoint, payment.getId());
    }

    // 6) 쿠폰 복원 (USED → ISSUED)
    if (payment.getCoupon() != null) {
      couponService.revertConsumption(payment.getId());
    }

    // 취소·환불 통합 알림톡 (자발적 취소는 전액 환불)
    alimTalkService.sendPaymentCancelled(payment, refund.getRefundAmount());

    return PaymentCancelResponse.builder()
        .paymentId(payment.getId())
        .refundId(refund.getId())
        .refundAmount(refund.getRefundAmount())
        .cancelledAt(now)
        .message("결제가 취소되었습니다.")
        .build();
  }

  /**
   * 관리자 강제 결제 취소. 결제 구조: 사이트 → PG → 임대인 송금. 임대인 송금 전(transferredAt==null)이면 관리자가 강제 취소 가능하고, 이미 송금
   * 완료된 건은 관리자도 취소 불가.
   *
   * <p>PG 승인(캡처)된 COMPLETED 건은 다날 취소 + 환불 이력 + 포인트/쿠폰 복원까지 수행. 아직 캡처 전인 PENDING/FAILED 건은 다날 호출 없이
   * 상태만 CANCELED 로 전이.
   */
  @Transactional
  public PaymentCancelResponse adminForceCancel(Long paymentId, String reason) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    // 임대인 송금 완료 후 / 이미 취소된 건은 관리자도 취소 불가.
    if (payment.getTransferredAt() != null
        || payment.getCancelledAt() != null
        || payment.getStatus() == PaymentStatus.CANCELED) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_CANCELABLE);
    }

    String cancelReason = (reason != null && !reason.isBlank()) ? reason : "관리자 강제 취소";
    boolean wasCaptured = payment.getStatus() == PaymentStatus.COMPLETED;

    // 빅스 예약이체 취소 — 반드시 다날보다 먼저(사용자 취소와 동일한 페어링 규칙). 캡처 전 결제는 예약이 없어 no-op.
    boolean bigsCanceled = transferService.cancelReservedForPayment(payment);

    // PG 승인(캡처)된 건만 다날 취소 호출 — 캡처 전 결제는 외부 취소 대상이 아님.
    if (wasCaptured && payment.getPgTransactionId() != null) {
      try {
        danalPaymentClient.cancel(
            DanalCancelRequest.builder()
                .method(payment.getMethod() != null ? payment.getMethod().name() : "CARD")
                .transactionId(payment.getPgTransactionId())
                .amount(payment.getFinalAmount())
                .cancelReason(cancelReason)
                .build(),
            payment.isPreSettlement());
      } catch (RuntimeException danalFailure) {
        if (bigsCanceled) {
          notifyCancelMismatch(payment);
        }
        throw danalFailure;
      }
    }

    LocalDateTime now = LocalDateTime.now();
    PaymentStatus previousStatus = payment.getStatus();
    logPaymentTransition(payment, previousStatus, PaymentStatus.CANCELED, "admin_force_cancel");
    securityAuditLogger.event(
        "payment_admin_force_cancelled",
        null,
        "PAYMENT",
        payment.getId(),
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of(
            "fromStatus", String.valueOf(previousStatus),
            "wasCaptured", String.valueOf(wasCaptured),
            "contractId",
                payment.getContract() != null
                    ? String.valueOf(payment.getContract().getId())
                    : "-"));
    payment.setStatus(PaymentStatus.CANCELED);
    payment.setCancelledAt(now);
    paymentRepository.save(payment);

    // Contract 상태 역전이: 캡처된 결제로 SCHEDULED 가 된 계약은 REGISTERED 로 복귀.
    Contract contract = payment.getContract();
    if (contract != null && contract.getStatus() == ContractStatus.SCHEDULED) {
      contract.setStatus(ContractStatus.REGISTERED);
    }

    Long refundId = null;
    BigDecimal refundAmount = BigDecimal.ZERO;

    // 캡처된 결제만 환불 이력 생성 + 포인트/쿠폰 복원.
    if (wasCaptured) {
      Refund refund =
          Refund.builder()
              .payment(payment)
              .user(payment.getUser())
              .refundAmount(payment.getFinalAmount())
              .refundType(RefundType.FULL)
              .refundReason(cancelReason)
              .requestedBy(payment.getUser() != null ? payment.getUser().getId() : null)
              .build();
      refund.setStatus(RefundStatus.COMPLETED);
      refund = refundRepository.save(refund);
      refundId = refund.getId();
      refundAmount = refund.getRefundAmount();

      int earnedAtPayment =
          payment.getFee() != null ? payment.getFee().intValue() / POINT_EARN_RATE : 0;
      if (earnedAtPayment > 0) {
        revokeEarnedPoints(payment.getUser().getId(), earnedAtPayment, payment.getId());
      }
      int usedPoint = payment.getPointDiscount().intValue();
      if (usedPoint > 0) {
        restoreUsedPoints(payment.getUser().getId(), usedPoint, payment.getId());
      }
      if (payment.getCoupon() != null) {
        couponService.revertConsumption(payment.getId());
      }

      // 캡처된 결제를 관리자 환불한 경우에만 취소·환불 통합 알림톡 발송 (캡처 전 건은 금액 이동이 없어 미발송)
      alimTalkService.sendPaymentCancelled(payment, refundAmount);
    }

    return PaymentCancelResponse.builder()
        .paymentId(payment.getId())
        .refundId(refundId)
        .refundAmount(refundAmount)
        .cancelledAt(now)
        .message("결제가 취소되었습니다.")
        .build();
  }

  public PaymentPageResponse getPayments(
      Long userId,
      LocalDate startDate,
      LocalDate endDate,
      PaymentStatus status,
      int page,
      int size) {
    Pageable pageable = PageRequest.of(page, size);
    Page<Payment> paymentPage =
        paymentRepository.findByUserIdWithFilters(userId, startDate, endDate, status, pageable);

    List<PaymentListResponse> payments =
        paymentPage.getContent().stream()
            .map(
                p ->
                    PaymentListResponse.builder()
                        .id(p.getId())
                        .orderId(p.getOrderId())
                        .orderName(p.getOrderName())
                        .contractId(p.getContract().getId())
                        .propertyAddress(p.getContract().getPropertyAddress())
                        .propertyAddressDetail(p.getContract().getPropertyAddressDetail())
                        .finalAmount(p.getFinalAmount())
                        .method(p.getMethod().name())
                        .cardCompany(p.getCardCompany())
                        .cardNumber(
                            p.getCardNumber() != null ? maskCardNumber(p.getCardNumber()) : null)
                        .status(p.getStatus().name())
                        .approvedAt(p.getApprovedAt())
                        .transferredAt(p.getTransferredAt())
                        .cancelledAt(p.getCancelledAt())
                        .createdAt(p.getCreatedAt())
                        .paymentDay(p.getContract().getPaymentDay())
                        .paymentType(
                            p.getContract().getPaymentType() != null
                                ? p.getContract().getPaymentType().name()
                                : null)
                        .nextPaymentDate(p.getContract().getNextPaymentDate())
                        .build())
            .toList();

    return PaymentPageResponse.builder()
        .payments(payments)
        .totalPages(paymentPage.getTotalPages())
        .totalElements(paymentPage.getTotalElements())
        .currentPage(paymentPage.getNumber())
        .build();
  }

  public PaymentDetailResponse getPaymentDetail(Long userId, Long paymentId) {
    Payment payment =
        paymentRepository
            .findByIdAndUserId(paymentId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    var contract = payment.getContract();
    java.math.BigDecimal feeRate = null;
    if (payment.getBaseAmount() != null
        && payment.getBaseAmount().compareTo(java.math.BigDecimal.ZERO) > 0
        && payment.getFee() != null) {
      feeRate =
          payment
              .getFee()
              .multiply(java.math.BigDecimal.valueOf(100))
              .divide(payment.getBaseAmount(), 2, java.math.RoundingMode.HALF_UP);
    }

    return PaymentDetailResponse.builder()
        .id(payment.getId())
        .userId(payment.getUser().getId())
        .contractId(contract.getId())
        .orderId(payment.getOrderId())
        .orderName(payment.getOrderName())
        .pgTransactionId(payment.getPgTransactionId())
        .method(payment.getMethod().name())
        .cardNumber(
            payment.getCardNumber() != null ? maskCardNumber(payment.getCardNumber()) : null)
        .cardCompany(payment.getCardCompany())
        .installmentMonths(payment.getInstallmentMonths())
        .baseAmount(payment.getBaseAmount())
        .couponDiscount(payment.getCouponDiscount())
        .pointDiscount(payment.getPointDiscount())
        .fee(payment.getFee())
        .preSettlementFee(payment.getPreSettlementFee())
        .finalAmount(payment.getFinalAmount())
        .status(payment.getStatus().name())
        .receiptUrl(payment.getReceiptUrl())
        .approvedAt(payment.getApprovedAt())
        .transferredAt(payment.getTransferredAt())
        .cancelledAt(payment.getCancelledAt())
        .createdAt(payment.getCreatedAt())
        .rentAmount(contract.getRentAmount())
        .managementFee(
            contract.getManagementFee() != null
                ? contract.getManagementFee()
                : java.math.BigDecimal.ZERO)
        .feeRate(feeRate)
        .tenantName(contract.getTenantName())
        .recipientName(contract.getLandlordName())
        .bankName(contract.getLandlordBankName())
        .accountNumber(
            MaskingUtil.maskAccountNumber(
                encryptionService.decrypt(contract.getLandlordAccountNumber())))
        .propertyAddress(contract.getPropertyAddress())
        .propertyAddressDetail(contract.getPropertyAddressDetail())
        .paymentDay(contract.getPaymentDay())
        .nextPaymentDate(contract.getNextPaymentDate())
        .paymentType(contract.getPaymentType() != null ? contract.getPaymentType().name() : null)
        .build();
  }

  public ReceiptResponse getReceipt(Long userId, Long paymentId) {
    Payment payment =
        paymentRepository
            .findByIdAndUserId(paymentId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    if (payment.getReceiptUrl() == null || payment.getReceiptUrl().isBlank()) {
      throw new CustomException(ErrorCode.RECEIPT_NOT_FOUND);
    }

    return ReceiptResponse.builder()
        .paymentId(paymentId)
        .receiptUrl(payment.getReceiptUrl())
        .generatedAt(
            payment.getApprovedAt() != null ? payment.getApprovedAt() : LocalDateTime.now())
        .build();
  }

  /** 다음 결제일 계산 (paymentDay 기준, 월말/계약종료일 고려) */
  private LocalDate calculateNextPaymentDate(Contract contract) {
    if (contract.getPaymentDay() == null) {
      return null;
    }
    LocalDate now = LocalDate.now();
    YearMonth currentMonth = YearMonth.from(now);
    LocalDate nextDate =
        currentMonth.atDay(Math.min(contract.getPaymentDay(), currentMonth.lengthOfMonth()));
    if (nextDate.isBefore(now) || nextDate.isEqual(now)) {
      nextDate =
          currentMonth
              .plusMonths(1)
              .atDay(
                  Math.min(contract.getPaymentDay(), currentMonth.plusMonths(1).lengthOfMonth()));
    }
    return nextDate;
  }

  private void earnPoints(Long userId, int amount, String description, Long paymentId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    int newBalance = user.getPointBalance() + amount;
    user.setPointBalance(newBalance);
    userRepository.save(user);

    pointRepository.save(
        Point.builder()
            .user(user)
            .amount(amount)
            .balance(newBalance)
            .pointType(PointType.EARN)
            .description(description)
            .relatedPaymentId(paymentId)
            .expiredAt(LocalDateTime.now().plusYears(1))
            .build());
  }

  private void revokeEarnedPoints(Long userId, int amount, Long paymentId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    int newBalance = user.getPointBalance() - amount;
    user.setPointBalance(newBalance);
    userRepository.save(user);

    pointRepository.save(
        Point.builder()
            .user(user)
            .amount(-amount)
            .balance(newBalance)
            .pointType(PointType.USE)
            .description("결제 취소로 적립 포인트 회수")
            .relatedPaymentId(paymentId)
            .build());
  }

  private void restoreUsedPoints(Long userId, int amount, Long paymentId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    int newBalance = user.getPointBalance() + amount;
    user.setPointBalance(newBalance);
    userRepository.save(user);

    pointRepository.save(
        Point.builder()
            .user(user)
            .amount(amount)
            .balance(newBalance)
            .pointType(PointType.EARN)
            .description("결제 취소로 사용 포인트 복원")
            .relatedPaymentId(paymentId)
            .expiredAt(LocalDateTime.now().plusYears(1))
            .build());
  }

  private void usePoints(Long userId, int amount, Long paymentId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    int newBalance = user.getPointBalance() - amount;
    user.setPointBalance(newBalance);
    userRepository.save(user);

    pointRepository.save(
        Point.builder()
            .user(user)
            .amount(-amount)
            .balance(newBalance)
            .pointType(PointType.USE)
            .description("결제 시 포인트 사용")
            .relatedPaymentId(paymentId)
            .build());
  }

  private String maskCardNumber(String cardNumber) {
    if (cardNumber == null || cardNumber.length() < 4) {
      return cardNumber;
    }
    return "**** **** **** " + cardNumber.substring(cardNumber.length() - 4);
  }

  /**
   * 결제 상태 전이 기록. 금액/카드번호/계좌 등 민감값은 남기지 않고 식별자와 상태만 남긴다. 사후 조사에서 "이 결제가 언제 어떤 경로로 어떤 상태가 됐는가"를 재구성하기
   * 위한 로그.
   */
  private void logPaymentTransition(
      Payment payment, PaymentStatus from, PaymentStatus to, String trigger) {
    try {
      Long contractId = payment.getContract() != null ? payment.getContract().getId() : null;
      log.info(
          "[PAYMENT] status_transition paymentId={} contractId={} from={} to={} trigger={}",
          payment.getId(),
          contractId,
          from,
          to,
          trigger);
    } catch (Exception e) {
      log.warn("[PAYMENT] status_transition 로깅 실패: {}", e.getMessage());
    }
  }
}

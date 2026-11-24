package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.coupon.CouponInitializer;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.service.CouponService;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.client.DanalPaymentClient;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalCancelRequest;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmRequest;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmResponse;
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
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import com.easyrent.backend.global.util.TokenHashUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 결제 준비/콜백 처리, 결제 내역 조회, 포인트 적립/차감 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

  public static final BigDecimal FEE_RATE =
      new BigDecimal("0.029"); // 기본 수수료율 2.9% (선정산은 +1.0% → 3.9%)
  private static final BigDecimal VAT_RATE = new BigDecimal("0.10"); // 수수료에 부과되는 부가세율
  private static final BigDecimal MIN_AMOUNT = new BigDecimal("100");
  // [포인트 종료 2026-10] 적립률 0 — 신규 결제는 적립하지 않는다. 기존 결제의 환불 회수·복원 경로는 그대로 둔다.
  private static final BigDecimal POINT_EARN_RATE = BigDecimal.ZERO; // 종료 전: 0.01 (수수료의 1%)
  private static final int MIN_POINT_BALANCE = 1000; // 보유 1,000P 이상일 때만 사용 가능
  private static final String EARN_DESCRIPTION = "결제 적립";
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
  private final AlertNotifier alertNotifier;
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
      alertNotifier.send(
          AlertChannel.PAYMENT,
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
  public static final String CANCEL_REQUESTED_MESSAGE =
      "취소 요청이 접수되었습니다. PG사 정책에 따라 영업일 기준 3~5일 소요될 수 있습니다.";

  /** 사용자 취소가 PG 거절로 보류됨 — 어드민 거래 내역의 '취소 요청' 건에서 재시도/다날 메일 요청으로 처리. */
  private void notifyCancelRequested(Payment payment, boolean bigsCanceled) {
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
          AlertLevel.CRITICAL,
          "결제 취소 요청 접수 — 다날 취소 실패",
          "사용자 취소 요청을 다날이 처리하지 못해 '취소 요청' 상태로 보류했습니다. 어드민 거래 내역에서 취소 재시도 후, 안 되면 다날에 메일로 요청하세요."
              + (bigsCanceled ? " 빅스 예약이체는 취소된 상태입니다." : "")
              + " 주문="
              + payment.getOrderId(),
          java.util.Map.of(
              "결제ID", String.valueOf(payment.getId()), "orderId", payment.getOrderId()),
          "cancel-requested:" + payment.getOrderId());
    } catch (Exception ignored) {
      // 알림 실패가 취소 요청 접수 결과를 바꾸면 안 된다.
    }
  }

  private static PaymentCancelResponse cancelPendingResponse(Payment payment) {
    return PaymentCancelResponse.builder()
        .paymentId(payment.getId())
        .refundAmount(payment.getFinalAmount())
        .message(CANCEL_REQUESTED_MESSAGE)
        .pending(true)
        .build();
  }

  public void notifyCancelMismatch(Payment payment) {
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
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

    assertPayable(contract);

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

    // 수수료 산정 (수수료·혜택 정책 2026-10-04): 쿠폰 → 부가세 → 포인트 순, 수수료·부가세는 각각 원 단위 반올림.
    //  - 적용 요율 = 기본 요율(일반 2.9% / 선정산 3.9%) − FEE_DISCOUNT 쿠폰 %p (0 미만은 0)
    //  - 쿠폰이 없으면 계약별 할인율(contract.discountRate, %)을 일반 요율 2.9%에 비율 적용
    //  - 선정산 판정: 결제일 다음 날 ~ 납부일 사이 영업일이 없으면 +1.0%p
    BigDecimal amountAfterCoupon = baseAmount.subtract(couponDiscount);
    PreSettlementService.PreSettlementInfo preSettlement =
        preSettlementService.evaluate(LocalDate.now(), contract.getNextPaymentDate());

    if (preSettlement.blocked()) {
      throw new CustomException(ErrorCode.PRESETTLEMENT_UNAVAILABLE);
    }
    // 당일 송금은 납부일 당일 23:30 마감 — 이후엔 당일 결제 불가.
    if (preSettlement.type() == PreSettlementService.PreSettlementType.SAME_DAY
        && preSettlementService.isSameDayCutoffPassed(LocalTime.now())) {
      throw new CustomException(ErrorCode.SAME_DAY_PAYMENT_CLOSED);
    }

    BigDecimal baseRate;
    if (coupon != null && coupon.getDiscountType() == Coupon.DiscountType.FEE_DISCOUNT) {
      if (CouponInitializer.SIGNUP_COUPON_CODE.equals(coupon.getCouponCode())
          && paymentRepository.existsByUserIdAndStatus(userId, PaymentStatus.COMPLETED)) {
        throw new CustomException(
            ErrorCode.COUPON_NOT_APPLICABLE, Map.of("message", "신규 가입 쿠폰은 첫 결제에만 사용할 수 있어요."));
      }
      baseRate =
          FEE_RATE.subtract(
              coupon.getDiscountValue().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
    } else {
      BigDecimal discountRate =
          contract.getDiscountRate() != null ? contract.getDiscountRate() : BigDecimal.ZERO;
      baseRate =
          FEE_RATE.multiply(
              BigDecimal.ONE.subtract(
                  discountRate.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)));
    }
    FeeBreakdown fees =
        FeeBreakdown.of(
            amountAfterCoupon,
            baseRate,
            preSettlement.applicable() ? preSettlementService.feeRate() : BigDecimal.ZERO);
    BigDecimal fee = fees.fee();
    BigDecimal preSettlementFee = fees.preSettlementFee();
    BigDecimal feeWithVat = fees.feeWithVat();

    // [포인트 종료 2026-10] 포인트 사용 중단 — 옛 클라이언트가 usePoint 를 보내도 0 으로 처리한다. 종료 전 검증 로직은 아래 주석.
    int usePoint = 0;
    // int usePoint = request.getUsePoint() != null ? request.getUsePoint() : 0;
    // if (usePoint < 0) {
    //   throw new CustomException(ErrorCode.INVALID_POINT_AMOUNT);
    // }
    if (usePoint > 0) {
      if (user.getPointBalance() < MIN_POINT_BALANCE) {
        throw new CustomException(
            ErrorCode.INSUFFICIENT_POINTS, Map.of("message", "포인트는 1,000P 이상 보유했을 때 사용할 수 있어요."));
      }
      if (user.getPointBalance() < usePoint) {
        throw new CustomException(
            ErrorCode.INSUFFICIENT_POINTS,
            Map.of(
                "message",
                String.format(
                    "보유 포인트가 부족합니다. (보유: %d원, 사용 요청: %d원)", user.getPointBalance(), usePoint)));
      }
      if (BigDecimal.valueOf(usePoint).compareTo(feeWithVat) > 0) {
        throw new CustomException(
            ErrorCode.INVALID_POINT_AMOUNT,
            Map.of(
                "message",
                String.format("포인트는 수수료(부가세 포함 %d원) 한도 내에서만 사용할 수 있습니다.", feeWithVat.intValue())));
      }
    }
    BigDecimal pointDiscount = BigDecimal.valueOf(usePoint);
    BigDecimal finalAmount = amountAfterCoupon.add(feeWithVat).subtract(pointDiscount);

    if (finalAmount.compareTo(MIN_AMOUNT) < 0) {
      // 포인트와 무관한 최저 결제 금액 미달 — 포인트 종료(2026-10) 후 잘못된 안내가 되지 않도록 코드 교체
      throw new CustomException(ErrorCode.MIN_ORDER_AMOUNT_NOT_MET);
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
    payment.setDueDate(contract.getNextPaymentDate());
    payment.setPayoutFingerprint(payoutFingerprint(contract));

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

    // 자정이 지나 결제일이 바뀌어도 수수료가 같으면 그대로 승인한다 (정책: 수수료가 변동될 때만 재결제).
    // 수수료가 바뀌는 경우 — 납부일 경과, 납부일 변경, 선정산 판정 변경 — 는 아래에서 거절한다.
    if (payment.getDueDate() != null && payment.getDueDate().isBefore(LocalDate.now())) {
      throw new CustomException(ErrorCode.PAYMENT_DATE_CHANGED);
    }

    // 당일 송금은 납부일 당일 23:30 마감 — 결제창을 띄운 채 마감을 넘겨 승인이 들어와도 거절.
    PreSettlementService.PreSettlementInfo approvalPreSettlement =
        preSettlementService.evaluate(LocalDate.now(), payment.getContract().getNextPaymentDate());
    if (approvalPreSettlement.blocked()) {
      throw new CustomException(ErrorCode.PRESETTLEMENT_UNAVAILABLE);
    }
    if (approvalPreSettlement.type() == PreSettlementService.PreSettlementType.SAME_DAY
        && preSettlementService.isSameDayCutoffPassed(LocalTime.now())) {
      throw new CustomException(ErrorCode.SAME_DAY_PAYMENT_CLOSED);
    }
    // 준비 후 계약 납부일이 바뀌었거나 선정산 판정이 달라졌으면 준비 금액으로 승인하지 않는다 (재결제).
    if ((payment.getDueDate() != null
            && !payment.getDueDate().equals(payment.getContract().getNextPaymentDate()))
        || approvalPreSettlement.applicable() != payment.isPreSettlement()) {
      throw new CustomException(ErrorCode.PAYMENT_DATE_CHANGED);
    }
    assertPayable(payment.getContract());
    if (payment.getPayoutFingerprint() == null
        || !payment.getPayoutFingerprint().equals(payoutFingerprint(payment.getContract()))) {
      throw new CustomException(ErrorCode.PAYMENT_CONTRACT_CHANGED);
    }
    // 준비 시점 검사는 다른 주문 승인으로 무효가 될 수 있으므로 PG 승인 전에 다시 확인한다.
    //  - 신규 가입 쿠폰: 그사이 다른 결제가 완료됐으면 첫 결제가 아니다
    //  - 포인트: 다른 주문에서 이미 써서 보유가 1,000P 미만이거나 사용분보다 적을 수 있다
    //  - 쿠폰: 준비 후 비활성화·만료됐으면(자정 경과 등) 사용 불가
    if (payment.getCoupon() != null) {
      Coupon coupon = payment.getCoupon();
      LocalDateTime approvalTime = LocalDateTime.now();
      if (!Boolean.TRUE.equals(coupon.getIsActive())) {
        throw new CustomException(ErrorCode.COUPON_NOT_APPLICABLE);
      }
      if ((coupon.getValidFrom() != null && approvalTime.isBefore(coupon.getValidFrom()))
          || (coupon.getValidUntil() != null && approvalTime.isAfter(coupon.getValidUntil()))) {
        throw new CustomException(ErrorCode.COUPON_EXPIRED);
      }
      couponService.assertUsable(payment.getUser().getId(), coupon.getId()); // 개별 발급분 만료·사용 여부
    }
    if (payment.getCoupon() != null
        && CouponInitializer.SIGNUP_COUPON_CODE.equals(payment.getCoupon().getCouponCode())
        && paymentRepository.existsByUserIdAndStatus(
            payment.getUser().getId(), PaymentStatus.COMPLETED)) {
      throw new CustomException(
          ErrorCode.COUPON_NOT_APPLICABLE, Map.of("message", "신규 가입 쿠폰은 첫 결제에만 사용할 수 있어요."));
    }
    int reservedPoint =
        payment.getPointDiscount() != null ? payment.getPointDiscount().intValue() : 0;
    int balance = payment.getUser().getPointBalance();
    if (reservedPoint > 0 && (balance < MIN_POINT_BALANCE || balance < reservedPoint)) {
      throw new CustomException(ErrorCode.INSUFFICIENT_POINTS);
    }

    // (알림만 얹고 예외는 그대로 다시 던진다 — 기존 동작 불변.)
    DanalConfirmResponse confirmed;
    try {
      // 다날 서버 승인 — 위/변조된 transactionId·amount 차단.
      // 실패 시 예외 전파로 트랜잭션 롤백 → 결제는 PENDING 으로 유지되어 재시도/fail 콜백에서 정리한다.
      confirmed =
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
    if (confirmed != null) {
      payment.applyCardApproval(
          confirmed.getCardNo(),
          confirmed.getCardName(),
          confirmed.getApproveNo(),
          confirmed.getInstallmentMonths());
    }
    paymentRepository.save(payment);

    // nextPaymentDate 는 변경하지 않는다. 사이클 전이 스케줄러(ContractCycleScheduler)가
    // PAID → REGISTERED 복귀 시점에 다음 사이클 결제일로 갱신한다.
    Contract contract = payment.getContract();
    boolean dueToday =
        contract.getNextPaymentDate() != null
            && !contract.getNextPaymentDate().isAfter(LocalDate.now());
    contract.setStatus(dueToday ? ContractStatus.TRANSFERRING : ContractStatus.SCHEDULED);
    contractRepository.save(contract);

    // 임대인 이체(빅스)는 승인 시 자동 등록하지 않는다 — 어드민 '빅스 이체 등록' 버튼으로만 등록한다.

    int earnedPoints = earnedPointsOf(payment);
    if (earnedPoints > 0) {
      earnPoints(payment.getUser().getId(), earnedPoints, EARN_DESCRIPTION, payment.getId());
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
   * <p>다날 취소가 실패하면(정산 후 취소 거절 등) 오류 대신 '취소 요청 접수'(cancelRequestedAt)로 보류한다 — 빅스 예약이체는 이미 취소돼 임대인
   * 송금이 나가지 않고, 어드민이 재시도 또는 다날 메일 요청으로 마무리한다.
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
    // 이미 취소 요청이 접수된 건 — 같은 안내를 다시 준다(멱등).
    if (payment.isCancelPending()) {
      return cancelPendingResponse(payment);
    }
    // 정책: 선정산 건은 취소 불가, 일반정산 건은 납부일 전날 23:00까지만 취소 가능. 송금 실패 건은 언제든 가능.
    if (!isUserCancelable(payment, LocalDateTime.now())) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_CANCELABLE);
    }

    // 1) 빅스 예약이체 취소 — 반드시 다날보다 먼저. 여기서 실패하면 예외 전파로 아무것도 취소되지 않는다.
    //    다날/빅스 둘 다 성공해야 진짜 취소다.
    boolean bigsCanceled = transferService.cancelReservedForPayment(payment);

    // 2) 다날 서버 취소 — 실패 시 '취소 요청 접수'로 보류 (결제는 유지, 임대인 송금은 차단)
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
      log.warn("다날 취소 실패 — 취소 요청으로 보류: orderId={}", payment.getOrderId(), danalFailure);
      payment.setCancelRequestedAt(LocalDateTime.now());
      paymentRepository.save(payment);
      notifyCancelRequested(payment, bigsCanceled);
      return cancelPendingResponse(payment);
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

    // 4) 적립 포인트 회수 · 사용 포인트 복원 · 쿠폰 복원
    revertBenefits(payment);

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
    return adminForceCancel(paymentId, reason, true);
  }

  @Transactional
  public PaymentCancelResponse adminForceCancel(Long paymentId, String reason, boolean notifyUser) {
    return adminForceCancel(paymentId, reason, notifyUser, false);
  }

  /**
   * @param pgAlreadyCanceled true 면 다날 취소 API 를 호출하지 않는다 — 다날이 메일 요청으로 이미 취소한 '취소 요청' 건을 우리 쪽에서
   *     마무리할 때만 쓴다(재호출하면 '이미 취소됨'으로 실패).
   */
  @Transactional
  public PaymentCancelResponse adminForceCancel(
      Long paymentId, String reason, boolean notifyUser, boolean pgAlreadyCanceled) {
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

    // PG 호출 생략은 사용자 취소 요청이 보류된 건에만 허용 — 일반 결제를 PG 취소 없이 취소 처리하는 실수를 막는다.
    if (pgAlreadyCanceled && !payment.isCancelPending() && payment.getTransferFailedAt() == null) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_CANCELABLE);
    }

    String cancelReason =
        (reason != null && !reason.isBlank())
            ? reason
            : payment.getTransferFailedAt() != null
                ? "임대인 송금 실패"
                : payment.isCancelPending() ? "사용자 취소 요청" : "관리자 강제 취소";
    boolean wasCaptured = payment.getStatus() == PaymentStatus.COMPLETED;

    // 빅스 예약이체 취소 — 반드시 다날보다 먼저(사용자 취소와 동일한 페어링 규칙). 캡처 전 결제는 예약이 없어 no-op.
    boolean bigsCanceled = transferService.cancelReservedForPayment(payment);

    // PG 승인(캡처)된 건만 다날 취소 호출 — 캡처 전 결제는 외부 취소 대상이 아님.
    if (wasCaptured && payment.getPgTransactionId() != null && !pgAlreadyCanceled) {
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
            "pgAlreadyCanceled", String.valueOf(pgAlreadyCanceled),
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

      revertBenefits(payment);

      // 캡처된 결제를 관리자 환불한 경우에만 취소·환불 통합 알림톡 발송 (캡처 전 건은 금액 이동이 없어 미발송)
      if (notifyUser) {
        alimTalkService.sendPaymentCancelled(payment, refundAmount);
      }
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
    // 정렬을 주지 않으면 DB가 오래된 순(PK 순)으로 내려준다 — 최신 결제가 먼저 오게 한다.
    Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
    Page<Payment> paymentPage =
        paymentRepository.findByUserIdWithFilters(userId, startDate, endDate, status, pageable);

    List<PaymentListResponse> payments =
        paymentPage.getContent().stream()
            .map(
                p ->
                    markTransferFailed(
                        PaymentListResponse.builder()
                            .id(p.getId())
                            .orderId(p.getOrderId())
                            .orderName(p.getOrderName())
                            .contractId(p.getContract().getId())
                            .propertyAddress(p.getContract().getPropertyAddress())
                            .propertyAddressDetail(p.getContract().getPropertyAddressDetail())
                            .propertyAddressAlias(p.getContract().getPropertyAddressAlias())
                            .finalAmount(p.getFinalAmount())
                            .method(p.getMethod().name())
                            .cardCompany(p.getCardCompany())
                            .cardNumber(
                                p.getCardNumber() != null
                                    ? maskCardNumber(p.getCardNumber())
                                    : null)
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
                            .build(),
                        p))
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

    PaymentDetailResponse detail =
        PaymentDetailResponse.builder()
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
            .couponName(payment.getCoupon() != null ? payment.getCoupon().getCouponName() : null)
            .pointDiscount(payment.getPointDiscount())
            .fee(payment.getFee())
            .preSettlementFee(payment.getPreSettlementFee())
            .vat(vatOf(payment))
            .cancelable(
                payment.getStatus() == PaymentStatus.COMPLETED
                    && payment.getTransferredAt() == null
                    && payment.getCancelledAt() == null
                    && !payment.isCancelPending()
                    && isUserCancelable(payment, LocalDateTime.now()))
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
            .paymentType(
                contract.getPaymentType() != null ? contract.getPaymentType().name() : null)
            .build();
    detail.setCancelRequested(payment.isCancelPending());
    detail.setTransferFailed(isTransferFailed(payment));
    return detail;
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

  /**
   * 수수료 분해. 총 수수료 = round(원금 × max(0, 기본 요율 + 선정산 요율)), 부가세 = round(총 수수료 × 10%). 화면 표시용으로 선정산분(원금
   * × 선정산 요율, 반올림)을 떼고 나머지를 기본 수수료로 둔다 — 쿠폰은 기본 요율부터 차감된다.
   */
  record FeeBreakdown(BigDecimal fee, BigDecimal preSettlementFee, BigDecimal vat) {
    static FeeBreakdown of(BigDecimal amount, BigDecimal baseRate, BigDecimal preSettlementRate) {
      BigDecimal total =
          amount
              .multiply(baseRate.add(preSettlementRate).max(BigDecimal.ZERO))
              .setScale(0, RoundingMode.HALF_UP);
      BigDecimal pre =
          amount.multiply(preSettlementRate).setScale(0, RoundingMode.HALF_UP).min(total);
      return new FeeBreakdown(
          total.subtract(pre), pre, total.multiply(VAT_RATE).setScale(0, RoundingMode.HALF_UP));
    }

    BigDecimal feeWithVat() {
      return fee.add(preSettlementFee).add(vat);
    }
  }

  private static PaymentListResponse markTransferFailed(PaymentListResponse r, Payment p) {
    r.setTransferFailed(isTransferFailed(p));
    r.setCancelRequested(p.isCancelPending());
    return r;
  }

  /** 송금 실패로 보여줄지 — 사용자가 취소를 마친 건은 '결제 취소'로 보여야 하므로 제외한다. */
  static boolean isTransferFailed(Payment p) {
    return p.getTransferredAt() == null
        && p.getTransferFailedAt() != null
        && p.getCancelledAt() == null;
  }

  static boolean isUserCancelable(Payment payment, LocalDateTime now) {
    // 송금 실패 건은 임대인에게 돈이 나가지 않았으므로 마감·선정산과 무관하게 사용자가 직접 취소한다.
    if (payment.getTransferFailedAt() != null) {
      return true;
    }
    if (payment.isPreSettlement()) {
      return false;
    }
    LocalDate dueDate =
        payment.getDueDate() != null
            ? payment.getDueDate()
            : payment.getContract().getNextPaymentDate();
    return dueDate == null || now.isBefore(dueDate.minusDays(1).atTime(23, 0));
  }

  /**
   * 전액 취소·환불 시 결제로 생긴 혜택을 되돌린다 — 사용자 취소·관리자 강제취소·관리자 환불 승인 공통. 적립 회수는 산식 재계산이 아니라 실제 적립 기록 기준(적립
   * 정책이 바뀐 과거 결제도 정확히 회수), 사용 포인트는 복원, 쿠폰은 USED → ISSUED.
   */
  public void revertBenefits(Payment payment) {
    int earnedAtPayment =
        pointRepository.sumAmountByPayment(payment.getId(), PointType.EARN, EARN_DESCRIPTION);
    if (earnedAtPayment > 0) {
      revokeEarnedPoints(payment.getUser().getId(), earnedAtPayment, payment.getId());
    }
    int usedPoint = payment.getPointDiscount() != null ? payment.getPointDiscount().intValue() : 0;
    if (usedPoint > 0) {
      restoreUsedPoints(payment.getUser().getId(), usedPoint, payment.getId());
    }
    if (payment.getCoupon() != null) {
      couponService.revertConsumption(payment.getId());
    }
  }

  /** 저장 금액에서 부가세 역산: 최종액 = 원금 + 수수료 + 선정산 + 부가세 − 포인트. 계산이 안 맞는 과거 결제는 null. */
  static BigDecimal vatOf(Payment payment) {
    if (payment.getFinalAmount() == null || payment.getBaseAmount() == null) {
      return null;
    }
    BigDecimal vat =
        payment
            .getFinalAmount()
            .subtract(payment.getBaseAmount())
            .add(nz(payment.getCouponDiscount()))
            .subtract(nz(payment.getFee()))
            .subtract(nz(payment.getPreSettlementFee()))
            .add(nz(payment.getPointDiscount()));
    return vat.signum() < 0 ? null : vat;
  }

  private static BigDecimal nz(BigDecimal value) {
    return value != null ? value : BigDecimal.ZERO;
  }

  /** 적립 포인트 = round((부가세 포함 수수료 − 사용 포인트) × 1%) = round((최종 결제액 − 원금) × 1%). */
  static int earnedPointsOf(Payment payment) {
    BigDecimal principal =
        payment
            .getBaseAmount()
            .subtract(
                payment.getCouponDiscount() != null
                    ? payment.getCouponDiscount()
                    : BigDecimal.ZERO);
    BigDecimal paidFee = payment.getFinalAmount().subtract(principal);
    return paidFee.signum() <= 0
        ? 0
        : paidFee.multiply(POINT_EARN_RATE).setScale(0, RoundingMode.HALF_UP).intValue();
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

  static void assertPayable(Contract contract) {
    if (contract.isPayoutFixRequired()) {
      throw new CustomException(ErrorCode.CONTRACT_PAYOUT_FIX_REQUIRED);
    }
    switch (contract.getStatus()) {
      case REGISTERED, PAID -> {}
      case SCHEDULED, TRANSFERRING ->
          throw new CustomException(ErrorCode.PAYMENT_ALREADY_IN_PROGRESS);
      case DRAFT, REVIEW_PENDING -> throw new CustomException(ErrorCode.CONTRACT_NOT_VERIFIED);
      default -> throw new CustomException(ErrorCode.CONTRACT_NOT_PAYABLE);
    }
  }

  private static BigDecimal contractTotal(Contract contract) {
    BigDecimal rent = contract.getRentAmount() != null ? contract.getRentAmount() : BigDecimal.ZERO;
    BigDecimal management =
        contract.getManagementFee() != null ? contract.getManagementFee() : BigDecimal.ZERO;
    return rent.add(management);
  }

  private static String payoutFingerprint(Contract contract) {
    return TokenHashUtil.sha256Hex(
        String.join(
            "|",
            String.valueOf(contract.getLandlordBankName()),
            String.valueOf(contract.getLandlordAccountNumber()),
            String.valueOf(contract.getLandlordDepositorName()),
            String.valueOf(contract.getLandlordName()),
            contractTotal(contract).stripTrailingZeros().toPlainString()));
  }
}

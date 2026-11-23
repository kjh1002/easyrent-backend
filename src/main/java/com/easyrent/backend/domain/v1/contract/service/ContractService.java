package com.easyrent.backend.domain.v1.contract.service;

import com.easyrent.backend.domain.v1.contract.dto.request.CreateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.request.UpdateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractCancelResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractListResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractPageResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractUploadUrlResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage;
import com.easyrent.backend.domain.v1.contract.entity.ContractFileVersion;
import com.easyrent.backend.domain.v1.contract.repository.ContractFileVersionRepository;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.domain.v1.payment.service.PreSettlementService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import com.easyrent.backend.global.util.OciUtil;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContractService {

  private final ContractRepository contractRepository;
  private final ContractFileVersionRepository contractFileVersionRepository;
  private final UserRepository userRepository;
  private final PaymentRepository paymentRepository;
  private final OciUtil ociUtil;
  private final EncryptionService encryptionService;
  private final AlertNotifier alertNotifier;
  private final NotificationService notificationService;
  private final AlimTalkService alimTalkService;
  private final PreSettlementService preSettlementService;

  @Transactional
  public ContractResponse create(Long userId, CreateContractRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    validatePaymentDay(request.getPaymentType(), request.getPaymentDay());

    // 클라가 제시한 파일 URL이 본인 소유 오브젝트인지 검증 (남의 계약서 열람 방지)
    validateFileUrlOwnership(request.getContractFileUrl(), userId);
    validateFileUrlOwnership(request.getExtensionFileUrl(), userId);
    validateFileUrlOwnership(request.getBusinessFileUrl(), userId);

    Contract contract =
        Contract.builder()
            .user(user)
            .tenantName(request.getTenantName())
            .landlordName(request.getLandlordName())
            .landlordPhone(request.getLandlordPhone())
            .landlordBankName(request.getLandlordBankName())
            .landlordAccountNumber(encryptionService.encrypt(request.getLandlordAccountNumber()))
            .landlordDepositorName(request.getLandlordDepositorName())
            .propertyAddress(request.getPropertyAddress())
            .propertyAddressAlias(request.getPropertyAddressAlias())
            .isCorporate(request.getIsCorporate() != null ? request.getIsCorporate() : false)
            .propertyType(request.getPropertyType())
            .rentAmount(request.getRentAmount())
            .managementFee(request.getManagementFee())
            .contractRentAmount(request.getContractRentAmount())
            .isExtended(request.getIsExtended() != null ? request.getIsExtended() : false)
            .paymentType(request.getPaymentType())
            .paymentDay(request.getPaymentDay())
            .contractFileUrl(request.getContractFileUrl())
            .extensionFileUrl(request.getExtensionFileUrl())
            .businessFileUrl(request.getBusinessFileUrl())
            .build();

    // 계좌번호를 암호화한 키 버전 기록 (KeyRotationBatch 가 구버전 행만 재암호화)
    contract.setKeyVersion(encryptionService.getCurrentKeyVersion());

    // 신규 계약은 분석 완료 전까지 DRAFT. 비동기 분석 워커가 성공 시 REGISTERED 로 전이.
    contract.setStatus(ContractStatus.DRAFT);
    contract.setLastAnalysisRequestedAt(Instant.now());

    String detail = request.getPropertyAddressDetail();
    contract.setPropertyAddressDetail(detail != null && !detail.isBlank() ? detail : null);

    if (request.getPaymentType() == PaymentType.ONE_TIME) {
      if (request.getOneTimePaymentDate() != null) {
        contract.setNextPaymentDate(request.getOneTimePaymentDate());
      } else {
        contract.setNextPaymentDate(LocalDate.now());
      }
    } else {
      contract.setNextPaymentDate(calculateNextPaymentDate(contract));
    }

    contract = contractRepository.save(contract);

    if (request.getContractFileUrl() != null && !request.getContractFileUrl().isBlank()) {
      contractFileVersionRepository.save(
          ContractFileVersion.builder()
              .contract(contract)
              .fileUrl(request.getContractFileUrl())
              .versionNumber(1)
              .build());
    }

    // E1 알림톡은 계좌가 실제로 '등록 확정'되는 시점(검수 통과 → REGISTERED)에 발송한다.
    // 검수 탈락 가능성이 있는 DRAFT 생성 시점에는 보내지 않는다.

    return toDecryptedResponse(contract);
  }

  /** 임대인 계좌 등록·변경 확인(E1) 알림톡 발송. 계좌번호는 복호화 후 마스킹하여 전달한다. */
  private void sendLandlordAccountAlimTalk(Contract contract, User user) {
    String accountNumber = safeDecrypt(contract.getLandlordAccountNumber());
    String bankName = contract.getLandlordBankName() != null ? contract.getLandlordBankName() : "";
    String accountInfo =
        (bankName.isBlank() ? "" : bankName + " ") + MaskingUtil.maskAccountNumber(accountNumber);
    alimTalkService.sendLandlordAccountRegistered(user, contract.getLandlordName(), accountInfo);
  }

  @Transactional
  public void markDocumentVerified(Long contractId, String fileType, Instant jobEnqueuedAt) {
    if (contractId == null) {
      return;
    }
    contractRepository
        .findByIdForUpdate(contractId)
        .ifPresent(c -> recordDocumentVerified(c, fileType, jobEnqueuedAt));
  }

  private void recordDocumentVerified(Contract c, String fileType, Instant jobEnqueuedAt) {
    if (isStaleAnalysis(c, jobEnqueuedAt) || c.getReviewStage() != ReviewStage.PENDING) {
      return;
    }
    switch (fileType) {
      case "lease" -> c.setLeaseVerified(true);
      case "business" -> c.setBusinessVerified(true);
      case "extension" -> c.setExtensionVerified(true);
      default -> {
        return;
      }
    }
    if (!allDocumentsVerified(c)) {
      return;
    }
    c.setStatus(ContractStatus.REGISTERED);
    c.setReviewStage(ReviewStage.AUTO_PASSED);
    c.setReviewedAt(LocalDateTime.now());
    sendLandlordAccountAlimTalk(c, c.getUser());
  }

  static boolean allDocumentsVerified(Contract c) {
    return c.isLeaseVerified()
        && (!Boolean.TRUE.equals(c.getIsCorporate()) || c.isBusinessVerified())
        && (!Boolean.TRUE.equals(c.getIsExtended()) || c.isExtensionVerified());
  }

  /**
   * 비동기 분석 워커가 Gemini 자동 검수 실패 시 호출. status=REVIEW_PENDING 로 바꿔 관리자 수동 검수 큐로 진입시킨다. 사용자에게는 "검수 중"
   * 알림 발송.
   */
  @Transactional
  public void markPendingManualReview(Long contractId, String aiFailReason, Instant jobEnqueuedAt) {
    if (contractId == null) {
      return;
    }
    contractRepository
        .findByIdForUpdate(contractId)
        .ifPresent(
            c -> {
              if (isStaleAnalysis(c, jobEnqueuedAt)) {
                return;
              }
              if (c.getReviewStage() != ReviewStage.PENDING) {
                return;
              }
              c.setStatus(ContractStatus.REVIEW_PENDING);
              c.setReviewStage(ReviewStage.AUTO_FAILED);
              c.setAiFailReason(aiFailReason);
              notifyReviewRequested(c, "AI 검수 보류", aiFailReason);

              notificationService.createAndSendNotification(
                  c.getUser(),
                  NotificationType.CONTRACT_REVIEW,
                  "계약서를 추가로 확인하고 있어요",
                  "AI가 확인하기 어려운 부분이 있어 관리자가 직접 검수 중이에요. 잠시만 기다려주세요.",
                  c.getId(),
                  "CONTRACT");
            });
  }

  /** 고액 월세 기준 — 이 금액 이상이면 입력 일치 여부와 무관하게 무조건 수동 검수(관리자 확인). */
  private static final long HIGH_RENT_MANUAL_REVIEW_THRESHOLD = 1_500_000L;

  /**
   * 사용자 입력값 ↔ AI가 계약서에서 추출한 값을 대조해 자동 검수를 판정한다. 임대인명·월세금액·계좌번호·주소가 모두 일치하고 월세가 고액(150만원↑)이 아니면
   * AUTO_PASSED, 하나라도 불일치하거나 고액 월세면 AUTO_FAILED → 관리자 수동 검수 큐로 보낸다. reviewStage=PENDING 인 계약만
   * 처리(멱등).
   *
   * @return AUTO_FAILED 사유(수동검수 사유). AUTO_PASSED 되거나 처리 대상이 아니면 null.
   */
  @Transactional
  public String reviewAgainstDocument(
      Long contractId, GeminiOcrService.ExtractedLeaseFields ai, Instant jobEnqueuedAt) {
    if (contractId == null || ai == null) {
      return null;
    }
    Contract c = contractRepository.findByIdForUpdate(contractId).orElse(null);
    // reviewStage==PENDING 만으로 멱등성을 보장(프론트가 status 를 먼저 REVIEW_PENDING 으로 바꿔도 동작).
    if (c == null || c.getReviewStage() != ReviewStage.PENDING) {
      return null;
    }
    if (isStaleAnalysis(c, jobEnqueuedAt)) {
      return null;
    }

    java.util.List<String> mismatches = new java.util.ArrayList<>();
    if (!nameMatches(c.getLandlordName(), ai.landlordName())) mismatches.add("임대인명");
    // 임차인명은 검수 대상에서 제외 — 부모 명의 계약을 자녀가 결제하거나 대납하는 등
    // 실제 결제자와 계약서상 임차인이 다를 수 있어 불일치가 정상 케이스임.
    if (!amountMatches(c.getRentAmount(), ai.monthlyRent())) mismatches.add("월세금액");
    if (!accountMatches(safeDecrypt(c.getLandlordAccountNumber()), ai.landlordAccountNumber()))
      mismatches.add("계좌번호");
    if (!addressMatches(fullAddress(c), ai.propertyAddress())) mismatches.add("주소");

    // OCR 오독으로 고액 월세가 자동승인되는 것을 막는 코드 가드(AI 프롬프트와 이중 안전망).
    boolean highRent = ai.monthlyRent() >= HIGH_RENT_MANUAL_REVIEW_THRESHOLD;

    if (mismatches.isEmpty() && !highRent) {
      recordDocumentVerified(c, "lease", jobEnqueuedAt);
      return null;
    }

    String reason;
    if (highRent && mismatches.isEmpty()) {
      reason = "월세 150만원 이상 — 관리자 수동 검수 대상";
    } else if (highRent) {
      reason = "월세 150만원 이상 및 입력값 불일치(" + String.join(", ", mismatches) + ") — 수동 검수";
    } else {
      reason = "입력값과 계약서 내용이 일치하지 않습니다: " + String.join(", ", mismatches);
    }
    c.setStatus(ContractStatus.REVIEW_PENDING);
    c.setReviewStage(ReviewStage.AUTO_FAILED);
    c.setAiFailReason(reason);
    notifyReviewRequested(c, "입력값 대조 불일치", reason);
    notificationService.createAndSendNotification(
        c.getUser(),
        NotificationType.CONTRACT_REVIEW,
        "계약서를 추가로 확인하고 있어요",
        "입력하신 정보와 계약서 내용을 대조 중이에요. 관리자가 직접 확인하고 있으니 잠시만 기다려주세요.",
        c.getId(),
        "CONTRACT");
    return reason;
  }

  /**
   * job 이 큐잉된 시점 이후 사용자가 새 분석을 요청했는지 검사. true 이면 worker 는 이 job 의 결과를 contract 에 적용하지 않는다.
   * jobEnqueuedAt 이 null 이면 검사하지 않음 (구버전 호환).
   */
  private static boolean isStaleAnalysis(Contract c, Instant jobEnqueuedAt) {
    if (jobEnqueuedAt == null) {
      return false;
    }
    Instant latest = c.getLastAnalysisRequestedAt();
    return latest != null && jobEnqueuedAt.isBefore(latest);
  }

  /** 공백 제거 + 소문자화 정규화. */
  private static String norm(String s) {
    return s == null ? "" : s.replaceAll("\\s+", "").toLowerCase();
  }

  /** 이름 일치: 정규화 후 동일 (AI가 못 읽어 빈 값이면 불일치 처리). */
  private static boolean nameMatches(String stored, String ai) {
    String a = norm(stored);
    return !a.isEmpty() && a.equals(norm(ai));
  }

  private static boolean sameAmount(BigDecimal a, BigDecimal b) {
    return a == null ? b == null : b != null && a.compareTo(b) == 0;
  }

  /** 금액 일치: 정수 동일. */
  private static boolean amountMatches(java.math.BigDecimal stored, long ai) {
    return stored == null ? ai == 0 : stored.longValue() == ai;
  }

  /** 계좌 일치: 숫자만 추출해 동일 (하이픈 등 무시). */
  private static boolean accountMatches(String stored, String ai) {
    String a = stored == null ? "" : stored.replaceAll("[^0-9]", "");
    String b = ai == null ? "" : ai.replaceAll("[^0-9]", "");
    return !a.isEmpty() && a.equals(b);
  }

  /**
   * 주소 일치: 정규화 후 동일/포함이면 일치. 지번↔도로명 표기 차이를 보정하기 위해, 공통 "법정동(…동)" 과 "호수(…호)" 를 모두 공유하면 같은 곳으로 본다(예:
   * "보국문로8길 80 (정릉동) 403호" ↔ "정릉동 226-25 403호").
   */
  private static boolean addressMatches(String stored, String ai) {
    if (norm(stored).isEmpty() || norm(ai).isEmpty()) return false;
    String a = norm(stored);
    String b = norm(ai);
    if (a.equals(b) || a.contains(b) || b.contains(a)) return true;
    java.util.Set<String> dong = suffixTokens(stored, "동");
    dong.retainAll(suffixTokens(ai, "동"));
    java.util.Set<String> ho = suffixTokens(stored, "호");
    ho.retainAll(suffixTokens(ai, "호"));
    return !dong.isEmpty() && !ho.isEmpty();
  }

  /**
   * 문자열에서 "{글자/숫자}+{접미}" 토큰(예: 정릉동, 403호) 집합 추출. 구분자(공백/괄호/쉼표 등)를 공백으로 바꿔 토큰 경계를 살린 뒤 추출하므로
   * "성북구정릉동"처럼 greedy 하게 붙지 않는다.
   */
  private static java.util.Set<String> suffixTokens(String s, String suffix) {
    java.util.Set<String> out = new java.util.HashSet<>();
    if (s == null) return out;
    String spaced = s.replaceAll("[^가-힣0-9]+", " ");
    java.util.regex.Matcher m =
        java.util.regex.Pattern.compile("([가-힣0-9]+" + suffix + ")").matcher(spaced);
    while (m.find()) out.add(m.group(1));
    return out;
  }

  private static String fullAddress(Contract c) {
    String base = c.getPropertyAddress();
    if (base == null) return "";
    String detail = c.getPropertyAddressDetail();
    return (detail == null || detail.isBlank()) ? base : base + " " + detail;
  }

  /**
   * 계약이 관리자 수동 검수 대기로 넘어갔을 때 슬랙 알림.
   *
   * <p>개인정보(임차인·임대인 이름, 주소, 계좌)는 넣지 않는다 — 계약 id 와 사유만 전달하고, 상세는 관리자 콘솔에서 확인한다. 억제 키를 계약별로 두어 같은 계약이
   * 재시도로 여러 번 걸려도 창당 1건만 나가게 한다.
   */
  private void notifyReviewRequested(Contract c, String trigger, String reason) {
    try {
      java.util.Map<String, String> ctx = new java.util.LinkedHashMap<>();
      ctx.put("계약ID", String.valueOf(c.getId()));
      ctx.put("유입", trigger);
      if (reason != null && !reason.isBlank()) {
        ctx.put("사유", reason.length() > 100 ? reason.substring(0, 100) + "…" : reason);
      }
      alertNotifier.send(
          AlertChannel.CONTRACT,
          AlertLevel.INFO,
          "계약서 검수 신청",
          "관리자 검수가 필요한 계약이 등록됐습니다. 관리자 콘솔 > 계약서 검수에서 확인해주세요.",
          ctx,
          "review-requested:" + c.getId());
    } catch (Exception ignored) {
      // 알림 실패가 검수 흐름을 막으면 안 된다.
    }
  }

  private String safeDecrypt(String encrypted) {
    if (encrypted == null || encrypted.isBlank()) return "";
    try {
      return encryptionService.decrypt(encrypted);
    } catch (Exception e) {
      return encrypted;
    }
  }

  /**
   * 관리자가 수동 검수에서 승인. reviewStage=MANUAL_APPROVED 로 도장을 찍는다.
   *
   * <p>원래는 AUTO_FAILED(AI 보류) 건만 허용했으나, 검수 대기(PENDING)·AI 승인(AUTO_PASSED)·반려 건까지 관리자가 모든 건을 수기로 바꿀
   * 수 있어야 한다는 요청으로 전면 허용.
   *
   * <ul>
   *   <li>결제 사이클에 들어간 계약(SCHEDULED/TRANSFERRING/PAID)은 status 를 되돌리지 않고 검수
   *       도장(reviewStage/reviewedAt 등)만 갱신한다.
   *   <li>반려(CANCELLED) 건 재승인 시 status=REGISTERED 로 되살리고 cancelledAt 을 비운다.
   *   <li>알림(푸시/알림톡)은 "미승인 → 승인" 전이 때만 보낸다. 이미 승인된 건에 도장만 다시 찍는 경우 사용자에게 중복 알림이 가면 안 된다.
   * </ul>
   *
   * @return 처리된 계약
   */
  @Transactional
  public Contract approveManualReview(Long contractId, Long adminId, String comment) {
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    ReviewStage prevStage = contract.getReviewStage();
    boolean wasApproved =
        prevStage == ReviewStage.AUTO_PASSED || prevStage == ReviewStage.MANUAL_APPROVED;
    boolean inPaymentCycle =
        contract.getStatus() == ContractStatus.SCHEDULED
            || contract.getStatus() == ContractStatus.TRANSFERRING
            || contract.getStatus() == ContractStatus.PAID;

    if (!inPaymentCycle) {
      contract.setStatus(ContractStatus.REGISTERED);
      contract.setCancelledAt(null); // 반려 건 재승인 시 취소 시각 제거
    }
    contract.setReviewStage(ReviewStage.MANUAL_APPROVED);
    contract.setLeaseVerified(true);
    contract.setBusinessVerified(true);
    contract.setExtensionVerified(true);
    contract.setReviewedAt(LocalDateTime.now());
    contract.setReviewedBy(adminId);
    contract.setReviewComment(comment);

    if (!wasApproved) {
      // E1. 임대인 계좌 등록 확정 알림톡 (관리자 수동 승인 경로)
      sendLandlordAccountAlimTalk(contract, contract.getUser());

      notificationService.createAndSendNotification(
          contract.getUser(),
          NotificationType.CONTRACT_REVIEW,
          "계약서 검수가 완료되었어요",
          "관리자 검수가 승인되어 계약이 활성화되었어요.",
          contract.getId(),
          "CONTRACT");
    }

    return contract;
  }

  /**
   * 관리자가 수동 검수에서 반려. status=CANCELLED + reviewStage=MANUAL_REJECTED, 사유 필수.
   *
   * <p>승인과 마찬가지로 모든 검수 단계에서 수기 반려를 허용한다. 단 결제가 이미 진행된 계약은 여기서 취소할 수 없다.
   *
   * @return 처리된 계약
   */
  @Transactional
  public Contract rejectManualReview(Long contractId, Long adminId, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    // 결제 사이클에 들어간 계약(SCHEDULED/TRANSFERRING/PAID)은 검수 반려로 취소하면 결제/송금
    // 상태와 어긋난다 — 이 경우는 결제 취소·계약 강제 해지 기능을 쓰도록 막는다.
    if (contract.getStatus() == ContractStatus.SCHEDULED
        || contract.getStatus() == ContractStatus.TRANSFERRING
        || contract.getStatus() == ContractStatus.PAID) {
      throw new CustomException(ErrorCode.CONTRACT_REJECT_PAYMENT_IN_PROGRESS);
    }

    boolean wasRejected = contract.getReviewStage() == ReviewStage.MANUAL_REJECTED;
    // 이미 반려 상태라도 사유가 바뀌면 사용자에게 다시 알린다(사유 정정 시 재고지).
    boolean reasonChanged = !reason.equals(contract.getReviewComment());

    LocalDateTime now = LocalDateTime.now();
    contract.setStatus(ContractStatus.CANCELLED);
    contract.setReviewStage(ReviewStage.MANUAL_REJECTED);
    contract.setReviewedAt(now);
    contract.setReviewedBy(adminId);
    contract.setReviewComment(reason);
    contract.setCancelledAt(now);

    // 최초 반려이거나, 재반려인데 사유가 달라졌으면 알림 발송.
    if (!wasRejected || reasonChanged) {
      notificationService.createAndSendNotification(
          contract.getUser(),
          NotificationType.CONTRACT_REVIEW,
          "계약서가 반려되었어요",
          "사유: " + reason,
          contract.getId(),
          "CONTRACT");
    }

    return contract;
  }

  /**
   * nextPaymentDate 가 today 인 SCHEDULED 계약을 TRANSFERRING 으로 전이.
   *
   * @return 전이된 계약 수
   */
  @Transactional
  public int markDuePaymentsAsTransferring(LocalDate today) {
    List<Contract> due =
        contractRepository.findByStatusAndNextPaymentDateLessThanEqualAndDeletedFalse(
            ContractStatus.SCHEDULED, today);
    for (Contract c : due) {
      c.setStatus(ContractStatus.TRANSFERRING);
    }
    return due.size();
  }

  /**
   * nextPaymentDate 가 today 이전인 PAID 계약을 REGISTERED 로 복귀시키고 nextPaymentDate 를 다음 사이클로 갱신.
   * RECURRING/ONE_TIME 모두 동일 적용 — ONE_TIME 도 결제 자동화만 안 할 뿐 계약 사이클은 계속 굴린다.
   *
   * @return 전이된 계약 수
   */
  @Transactional
  public int restorePaidToRegistered(LocalDate today) {
    List<Contract> completed =
        contractRepository.findByStatusAndNextPaymentDateBeforeAndDeletedFalse(
            ContractStatus.PAID, today);
    for (Contract c : completed) {
      c.setStatus(ContractStatus.REGISTERED);
      c.setNextPaymentDate(calculateNextPaymentDate(c));
    }
    return completed.size();
  }

  /**
   * 결제 미진입 상태(REGISTERED/REVIEW_PENDING) 계약 중 nextPaymentDate 가 today 이전인 건을 다음 사이클로 갱신. 상태는 그대로
   * 유지. RECURRING/ONE_TIME 모두 동일 적용. DRAFT 는 {@code DraftCleanupScheduler} 가 24h 후 정리하므로 본 메서드 대상이
   * 아니다.
   *
   * @return 갱신된 계약 수
   */
  @Transactional
  public int rollForwardOverduePrePayment(LocalDate today) {
    int count = 0;
    for (ContractStatus status :
        List.of(ContractStatus.REGISTERED, ContractStatus.REVIEW_PENDING)) {
      List<Contract> overdue =
          contractRepository.findByStatusAndNextPaymentDateBeforeAndDeletedFalse(status, today);
      for (Contract c : overdue) {
        c.setNextPaymentDate(calculateNextPaymentDate(c));
        count++;
      }
    }
    return count;
  }

  public ContractPageResponse getContracts(Long userId, ContractStatus status, int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    Page<Contract> contractPage =
        contractRepository.findByUserIdAndStatus(userId, status, pageable);

    List<Long> contractIds = contractPage.getContent().stream().map(Contract::getId).toList();
    Map<Long, Long> latestPaymentIdByContract =
        contractIds.isEmpty()
            ? Collections.emptyMap()
            : paymentRepository.findLatestPaymentIdsByContractIds(contractIds).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

    // stateChangedAt 계산용 — latest Payment 를 batch fetch.
    Map<Long, Payment> latestPaymentById =
        latestPaymentIdByContract.isEmpty()
            ? Collections.emptyMap()
            : paymentRepository.findAllById(latestPaymentIdByContract.values()).stream()
                .collect(Collectors.toMap(Payment::getId, p -> p));

    List<ContractListResponse> contracts =
        contractPage.getContent().stream()
            .map(
                c -> {
                  Long paymentId = latestPaymentIdByContract.get(c.getId());
                  Payment latestPayment =
                      paymentId != null ? latestPaymentById.get(paymentId) : null;
                  ContractListResponse response =
                      ContractListResponse.from(c, paymentId, latestPayment);
                  response.setCancelRequiredPaymentId(cancelRequiredPaymentId(c));
                  return response;
                })
            .toList();

    return ContractPageResponse.builder()
        .feeRate(PaymentService.FEE_RATE.movePointRight(2).doubleValue())
        .contracts(contracts)
        .totalPages(contractPage.getTotalPages())
        .totalElements(contractPage.getTotalElements())
        .currentPage(contractPage.getNumber())
        .build();
  }

  public ContractResponse getContract(Long userId, Long contractId) {
    Contract contract =
        contractRepository
            .findByIdAndUserIdAndDeletedFalse(contractId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));
    ContractResponse response = toDecryptedResponse(contract);
    applyPreSettlement(response, contract);
    return response;
  }

  /** 선정산(당일/주말·공휴일·연휴 결제) 판정 결과를 응답에 채운다. */
  private void applyPreSettlement(ContractResponse response, Contract contract) {
    PreSettlementService.PreSettlementInfo info =
        preSettlementService.evaluate(LocalDate.now(), contract.getNextPaymentDate());
    response.setIsPreSettlement(info.applicable());
    response.setPaymentBlocked(info.blocked());
    response.setPreSettlementType(info.type() != null ? info.type().name() : null);
    response.setPreSettlementFeeRate(preSettlementService.feeRatePercent());
    response.setPreSettlementFee(
        info.applicable()
            ? preSettlementService.calculateFee(
                contract.getRentAmount(), contract.getManagementFee())
            : BigDecimal.ZERO);
  }

  @Transactional
  public ContractResponse update(Long userId, Long contractId, UpdateContractRequest request) {
    Contract contract =
        contractRepository
            .findByIdAndUserIdAndDeletedFalse(contractId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    // 클라가 제시한 파일 URL이 본인 소유 오브젝트인지 검증 (남의 계약서 열람 방지)
    validateFileUrlOwnership(request.getContractFileUrl(), userId);
    validateFileUrlOwnership(request.getExtensionFileUrl(), userId);
    validateFileUrlOwnership(request.getBusinessFileUrl(), userId);

    boolean resubmitting =
        contract.getStatus() == ContractStatus.CANCELLED
            && contract.getReviewStage() == ReviewStage.MANUAL_REJECTED;
    if (contract.getStatus() == ContractStatus.CANCELLED && !resubmitting) {
      throw new CustomException(ErrorCode.CANNOT_MODIFY_EXPIRED_CONTRACT);
    }
    // 송금 대기(SCHEDULED)·송금 중(TRANSFERRING)·송금 완료(PAID, 다음 날 REGISTERED 복귀 전)에는 어떤 필드도 수정 불가.
    // 결제 전(DRAFT/REGISTERED/REVIEW_PENDING)은 그대로 수정 가능.
    // 송금 실패 건은 failTransfer 가 REGISTERED 로 되돌리므로 계좌 수정이 막히지 않는다.
    if (contract.getStatus() == ContractStatus.SCHEDULED
        || contract.getStatus() == ContractStatus.TRANSFERRING
        || contract.getStatus() == ContractStatus.PAID) {
      throw new CustomException(ErrorCode.CONTRACT_PAYOUT_LOCKED);
    }
    // 송금 실패한 결제를 취소하지 않은 채 계좌만 고치면 재결제로 이중 결제가 된다 — 취소가 먼저.
    if (cancelRequiredPaymentId(contract) != null) {
      throw new CustomException(ErrorCode.CONTRACT_PAYOUT_CANCEL_REQUIRED);
    }

    // 변경 전 임대인 계좌 정보 스냅샷 (E1 알림톡: 실제 변경 시에만 발송하기 위함)
    boolean wasRegistered = contract.getStatus() == ContractStatus.REGISTERED;
    String oldAccount = safeDecrypt(contract.getLandlordAccountNumber());
    String oldBankName = contract.getLandlordBankName();
    String oldLandlordName = contract.getLandlordName();
    String oldDepositorName = contract.getLandlordDepositorName();
    BigDecimal oldRentAmount = contract.getRentAmount();
    BigDecimal oldManagementFee = contract.getManagementFee();

    if (request.getTenantName() != null) {
      contract.setTenantName(request.getTenantName());
    }
    if (request.getLandlordName() != null) {
      contract.setLandlordName(request.getLandlordName());
    }
    if (request.getLandlordPhone() != null) {
      contract.setLandlordPhone(request.getLandlordPhone());
    }
    if (request.getLandlordBankName() != null) {
      contract.setLandlordBankName(request.getLandlordBankName());
    }
    if (request.getLandlordAccountNumber() != null) {
      contract.setLandlordAccountNumber(
          encryptionService.encrypt(request.getLandlordAccountNumber()));
      contract.setKeyVersion(encryptionService.getCurrentKeyVersion());
    }
    if (request.getLandlordDepositorName() != null) {
      contract.setLandlordDepositorName(request.getLandlordDepositorName());
    }
    if (request.getPropertyAddress() != null) {
      contract.setPropertyAddress(request.getPropertyAddress());
    }
    if (request.getPropertyAddressDetail() != null) {
      contract.setPropertyAddressDetail(
          request.getPropertyAddressDetail().isBlank() ? null : request.getPropertyAddressDetail());
    }
    if (request.getPropertyAddressAlias() != null) {
      contract.setPropertyAddressAlias(request.getPropertyAddressAlias());
    }
    if (request.getIsCorporate() != null) {
      contract.setIsCorporate(request.getIsCorporate());
    }
    if (request.getPropertyType() != null) {
      contract.setPropertyType(request.getPropertyType());
    }
    if (request.getRentAmount() != null) {
      contract.setRentAmount(request.getRentAmount());
    }
    if (request.getManagementFee() != null) {
      contract.setManagementFee(request.getManagementFee());
    }
    if (request.getContractRentAmount() != null) {
      contract.setContractRentAmount(request.getContractRentAmount());
    }
    if (request.getIsExtended() != null) {
      contract.setIsExtended(request.getIsExtended());
    }
    if (request.getAutoRenewal() != null) {
      contract.setAutoRenewal(request.getAutoRenewal());
    }
    if (request.getPaymentType() != null) {
      contract.setPaymentType(request.getPaymentType());
    }
    if (request.getPaymentDay() != null) {
      validatePaymentDay(contract.getPaymentType(), request.getPaymentDay());
      contract.setPaymentDay(request.getPaymentDay());
      if (contract.getPaymentType() == PaymentType.RECURRING) {
        contract.setNextPaymentDate(calculateNextPaymentDate(contract));
      }
    }
    // ONE_TIME 결제일 처리
    if (request.getOneTimePaymentDate() != null) {
      contract.setNextPaymentDate(request.getOneTimePaymentDate());
    } else if (request.getPaymentType() == PaymentType.ONE_TIME
        && request.getOneTimePaymentDate() == null
        && request.getPaymentDay() != null) {
      // paymentDay만 보내고 oneTimePaymentDate가 없으면 paymentDay 기반으로 설정
      LocalDate now = LocalDate.now();
      LocalDate next = now.withDayOfMonth(Math.min(request.getPaymentDay(), now.lengthOfMonth()));
      if (next.isBefore(now) || next.isEqual(now)) {
        next = next.plusMonths(1);
      }
      contract.setNextPaymentDate(next);
    }

    boolean needsReVerification = false;
    boolean leaseFileChanged =
        isFileChanged(request.getContractFileUrl(), contract.getContractFileUrl());

    if (leaseFileChanged) {
      int nextVersion =
          contractFileVersionRepository.findMaxVersionNumberByContractId(contractId).orElse(0) + 1;
      contractFileVersionRepository.save(
          ContractFileVersion.builder()
              .contract(contract)
              .fileUrl(request.getContractFileUrl())
              .versionNumber(nextVersion)
              .build());
      contract.setContractFileUrl(request.getContractFileUrl());
      contract.setLeaseVerified(false);
      needsReVerification = true;
    }

    if (isFileChanged(request.getExtensionFileUrl(), contract.getExtensionFileUrl())) {
      contract.setExtensionFileUrl(request.getExtensionFileUrl());
      contract.setExtensionVerified(false);
      needsReVerification = true;
    }

    if (isFileChanged(request.getBusinessFileUrl(), contract.getBusinessFileUrl())) {
      contract.setBusinessFileUrl(request.getBusinessFileUrl());
      contract.setBusinessVerified(false);
      needsReVerification = true;
    }

    if (needsReVerification) {
      contract.setStatus(ContractStatus.DRAFT);
      // 새 분석을 받기 위해 검수 단계 초기화. 이걸 안 하면 워커의 reviewStage==PENDING 가드에 막혀
      // 새 분석 결과가 contract 에 적용되지 않는다.
      contract.setReviewStage(ReviewStage.PENDING);
      contract.setAiFailReason(null);
      // 워커가 이 시점 이전에 큐잉된 stale job 의 결과는 contract 에 적용하지 않도록.
      contract.setLastAnalysisRequestedAt(Instant.now());
    }

    // 클라이언트가 지정할 수 있는 상태는 '직접 검수 요청'(REVIEW_PENDING) 뿐이다.
    // REGISTERED 같은 검수 통과 상태는 분석 워커(reviewAgainstDocument)만
    // 설정한다. 클라이언트가 REGISTERED 를 보내면 방금 나온 AI 검수 결과(reviewStage)와 불일치가
    // 생기고(검수 미완료인데 등록 완료로 보임) 검수를 우회할 수 있으므로 무시한다.
    if (request.getStatus() == ContractStatus.REVIEW_PENDING) {
      boolean wasAlreadyPending = contract.getStatus() == ContractStatus.REVIEW_PENDING;
      contract.setStatus(ContractStatus.REVIEW_PENDING);
      if (!wasAlreadyPending) {
        notifyReviewRequested(contract, "사용자 직접 검수 요청", null);
      }
    }

    boolean landlordAccountChanged =
        !java.util.Objects.equals(oldAccount, safeDecrypt(contract.getLandlordAccountNumber()))
            || !java.util.Objects.equals(oldBankName, contract.getLandlordBankName())
            || !java.util.Objects.equals(oldLandlordName, contract.getLandlordName())
            || !java.util.Objects.equals(oldDepositorName, contract.getLandlordDepositorName());
    boolean payoutChanged =
        landlordAccountChanged
            || !sameAmount(oldRentAmount, contract.getRentAmount())
            || !sameAmount(oldManagementFee, contract.getManagementFee());

    if (landlordAccountChanged) {
      contract.setPayoutFixRequired(false);
    }

    if (payoutChanged) {
      if (!leaseFileChanged && !resubmitting) {
        String reason = "계약서 재제출 없이 임대인 정보 또는 금액 변경 — 재검수";
        boolean alreadyNotified = contract.getStatus() == ContractStatus.REVIEW_PENDING;
        contract.setStatus(ContractStatus.REVIEW_PENDING);
        contract.setReviewStage(ReviewStage.AUTO_FAILED);
        contract.setAiFailReason(reason);
        if (!alreadyNotified) {
          notifyReviewRequested(contract, "임대인 정보·금액 변경", reason);
        }
      }
    }

    if (resubmitting) {
      String reason = "반려 후 재제출 — 관리자 재검수";
      boolean alreadyNotified = contract.getStatus() == ContractStatus.REVIEW_PENDING;
      contract.setStatus(ContractStatus.REVIEW_PENDING);
      contract.setReviewStage(ReviewStage.AUTO_FAILED);
      contract.setAiFailReason(reason);
      contract.setCancelledAt(null);
      contract.setLeaseVerified(false);
      contract.setBusinessVerified(false);
      contract.setExtensionVerified(false);
      if (!alreadyNotified) {
        notifyReviewRequested(contract, "반려 후 재제출", reason);
      }
    }

    contract = contractRepository.save(contract);

    // E1. 이미 등록 완료된(REGISTERED) 계약의 임대인 계좌가 실제로 바뀐 경우에만 '변경 확인' 알림톡 발송.
    // DRAFT/검수중 계약은 등록 확정 시점(REGISTERED 전이)에 발송되므로 여기서는 제외 → 중복 방지.
    if (wasRegistered && landlordAccountChanged) {
      sendLandlordAccountAlimTalk(contract, contract.getUser());
    }

    return toDecryptedResponse(contract);
  }

  /**
   * 사용자 DELETE 요청 진입점. 현재 상태에 따라 두 흐름으로 분기한다:
   *
   * <ul>
   *   <li>SCHEDULED → 결제 취소 (status = CANCELLED, deleted = true). PG 결제는 완료됐고 관리자 송금은 아직이라 회수 가능한
   *       정상 결제 취소 창.
   *   <li>DRAFT / REGISTERED → 등록 내역 삭제 (deleted = true, 상태 미변경). 결제 자체가 진행되지 않은 단계라 "취소할 결제" 가 없어
   *       CANCELLED 로 흘리지 않는다.
   *   <li>그 외 (TRANSFERRING / PAID / CANCELLED) → {@code CONTRACT_NOT_DELETABLE}. 송금이 이미 진행 중이거나
   *       완료된 상태는 사용자 단독으로 되돌릴 수 없다.
   * </ul>
   *
   * <p>CANCELLED 와 "등록 내역 삭제" 는 도메인상 다른 개념이다 (계약 상태 재설계 문서 §2 참조). 본 메서드는 단일 HTTP DELETE 엔드포인트가 두
   * 흐름을 모두 받아 처리하도록 dispatch 역할을 한다.
   */
  @Transactional
  public ContractCancelResponse delete(Long userId, Long contractId) {
    Contract contract =
        contractRepository
            .findByIdAndUserIdAndDeletedFalse(contractId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    ContractStatus status = contract.getStatus();
    if (status == ContractStatus.SCHEDULED) {
      return cancelPayment(contract, userId);
    }
    // 검수대기(REVIEW_PENDING)도 사용자가 요청을 철회(삭제)할 수 있게 허용.
    // soft-delete 되면 admin 검수 큐(deletedFalse 필터)에서도 자동 제외됨.
    if (status == ContractStatus.DRAFT
        || status == ContractStatus.REGISTERED
        || status == ContractStatus.REVIEW_PENDING) {
      return deleteRegistration(contract);
    }
    throw new CustomException(ErrorCode.CONTRACT_NOT_DELETABLE);
  }

  private ContractCancelResponse cancelPayment(Contract contract, Long userId) {
    Long contractId = contract.getId();
    List<Payment> pendingPayments =
        paymentRepository.findByUserIdAndStatus(userId, Payment.PaymentStatus.PENDING);
    boolean hasPendingForContract =
        pendingPayments.stream().anyMatch(p -> p.getContract().getId().equals(contractId));
    if (hasPendingForContract) {
      throw new CustomException(ErrorCode.PENDING_PAYMENT_EXISTS);
    }

    LocalDateTime now = LocalDateTime.now();
    contract.setStatus(ContractStatus.CANCELLED);
    contract.setCancelledAt(now);
    contract.setDeleted(true);
    contractRepository.save(contract);

    paymentRepository
        .findActiveCycleByContractId(contractId)
        .ifPresent(
            payment -> {
              payment.setCancelledAt(now);
              paymentRepository.save(payment);
            });

    return ContractCancelResponse.builder()
        .message("결제가 취소되었습니다.")
        .contractId(contractId)
        .status(ContractStatus.CANCELLED)
        .cancelledAt(now)
        .build();
  }

  private ContractCancelResponse deleteRegistration(Contract contract) {
    LocalDateTime now = LocalDateTime.now();
    contract.setDeleted(true);
    contractRepository.save(contract);

    return ContractCancelResponse.builder()
        .message("등록 내역이 삭제되었습니다.")
        .contractId(contract.getId())
        .status(contract.getStatus())
        .cancelledAt(now)
        .build();
  }

  public ContractUploadUrlResponse createUploadUrl(Long userId, String fileName) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    var result = ociUtil.createContractUploadUrl(userId, user.getProviderId(), fileName);
    return ContractUploadUrlResponse.builder()
        .uploadUrl(result.uploadUrl())
        .fileUrl(result.fileUrl())
        .viewUrl(result.viewUrl())
        .objectName(result.objectName())
        .expiresAt(result.expiresAt())
        .build();
  }

  /**
   * 계약서/연장서/사업자등록증 파일 조회용 Presigned URL 발급.
   *
   * @param type lease(기본), extension, business
   */
  /**
   * 클라이언트가 계약 생성/수정 시 제시한 파일 URL의 objectName이 요청자 본인 소유(`contracts/{userId}/`)인지 검증한다. 업로드
   * objectName 규칙은 {@link OciUtil#createContractUploadUrl}의 {@code contracts/{userId}/...}. 남의 오브젝트
   * 경로를 저장해 이후 읽기 URL로 열람하는 것을 차단. null/blank는 미첨부이므로 통과.
   */
  private void validateFileUrlOwnership(String fileUrl, Long userId) {
    if (fileUrl == null || fileUrl.isBlank()) {
      return;
    }
    // 호스트·버킷 검증 — 우리 오브젝트 스토리지 URL 이 아니면 차단(타 버킷 PAR 발급 시도 방지).
    if (!ociUtil.isOwnStorageUrl(fileUrl)) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
    int idx = fileUrl.indexOf("/o/");
    if (idx < 0) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
    String objectName = URLDecoder.decode(fileUrl.substring(idx + 3), StandardCharsets.UTF_8);
    int q = objectName.indexOf('?');
    if (q >= 0) {
      objectName = objectName.substring(0, q);
    }
    if (!objectName.startsWith("contracts/" + userId + "/")) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
  }

  public ContractFileViewUrlResponse getContractFileViewUrl(
      Long userId, Long contractId, String type) {
    Contract contract =
        contractRepository
            .findByIdAndUserIdAndDeletedFalse(contractId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    String fileUrl = null;
    if ("extension".equalsIgnoreCase(type)) {
      fileUrl = contract.getExtensionFileUrl();
    } else if ("business".equalsIgnoreCase(type)) {
      fileUrl = contract.getBusinessFileUrl();
    } else {
      fileUrl = contract.getContractFileUrl();
    }

    if (fileUrl == null || fileUrl.isBlank()) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }
    String viewUrl = ociUtil.createContractReadUrl(fileUrl);
    if (viewUrl == null) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
    Date expiresAt = new Date(System.currentTimeMillis() + 3600 * 1000L);
    return ContractFileViewUrlResponse.builder().viewUrl(viewUrl).expiresAt(expiresAt).build();
  }

  /** 계좌번호를 복호화하여 ContractResponse를 생성 */
  private ContractResponse toDecryptedResponse(Contract contract) {
    ContractResponse response = ContractResponse.from(contract);
    response.setLandlordAccountNumber(
        encryptionService.decrypt(contract.getLandlordAccountNumber()));
    response.setTransferFailed(contract.isPayoutFixRequired());
    response.setCancelRequiredPaymentId(cancelRequiredPaymentId(contract));
    return response;
  }

  /** 송금 실패 후 사용자가 아직 취소(요청)하지 않은 결제 id. 있으면 계좌 수정보다 결제 취소가 먼저다. */
  private Long cancelRequiredPaymentId(Contract contract) {
    if (!contract.isPayoutFixRequired()) {
      return null;
    }
    return paymentRepository.findUncancelledTransferFailedPaymentId(contract.getId()).orElse(null);
  }

  /** 파일 URL이 새로 지정되었고 기존 값과 다른 경우 true */
  private boolean isFileChanged(String newUrl, String currentUrl) {
    return newUrl != null && !newUrl.isBlank() && !newUrl.equals(currentUrl);
  }

  private void validatePaymentDay(PaymentType paymentType, Integer paymentDay) {
    if (paymentType == PaymentType.RECURRING
        && (paymentDay == null || paymentDay < 1 || paymentDay > 28)) {
      throw new CustomException(ErrorCode.INVALID_PAYMENT_DAY);
    }
  }

  /**
   * 다음 사이클의 nextPaymentDate 계산. anchor 일자는 contract.paymentDay 우선, 없으면 현재 nextPaymentDate 의 일자. 월
   * 말일을 초과하면 해당 월 말일로 보정. 오늘 이후 가장 가까운 anchor 일자를 반환.
   */
  private LocalDate calculateNextPaymentDate(Contract contract) {
    Integer anchorDay = contract.getPaymentDay();
    if (anchorDay == null && contract.getNextPaymentDate() != null) {
      anchorDay = contract.getNextPaymentDate().getDayOfMonth();
    }
    if (anchorDay == null) {
      return null;
    }
    LocalDate now = LocalDate.now();
    YearMonth currentMonth = YearMonth.from(now);
    LocalDate nextDate = currentMonth.atDay(Math.min(anchorDay, currentMonth.lengthOfMonth()));
    if (!nextDate.isAfter(now)) {
      YearMonth nextMonth = currentMonth.plusMonths(1);
      nextDate = nextMonth.atDay(Math.min(anchorDay, nextMonth.lengthOfMonth()));
    }
    return nextDate;
  }
}

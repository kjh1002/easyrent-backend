package com.easyrent.backend.domain.v1.terms;

import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 앱 기동 시 TermsAgreements 테이블이 비어 있으면 기본 약관 데이터 삽입 */
@Component
@RequiredArgsConstructor
public class TermsAgreementInitializer {

  private final TermsAgreementRepository termsAgreementRepository;

  @PostConstruct
  @Transactional
  public void init() {
    // [포인트 종료 2026-10] 포인트 운영 정책을 목록에서 내린다. 동의 이력(terms_users) 보존을 위해 삭제하지 않는다.
    termsAgreementRepository
        .findByCodeAndIsActiveTrue("POINT_POLICY")
        .ifPresent(t -> t.update(null, null, null, null, null, false, null));

    if (termsAgreementRepository.count() > 0) {
      return; // 이미 데이터 있으면 아무 것도 안 함
    }

    termsAgreementRepository.saveAll(
        List.of(
            TermsAgreement.builder()
                .code("SERVICE")
                .category("REQUIRED")
                .title("서비스 이용약관")
                .isRequired(true)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.SERVICE)
                .build(),
            TermsAgreement.builder()
                .code("PRIVACY")
                .category("REQUIRED")
                .title("개인정보 처리방침")
                .isRequired(true)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.PRIVACY)
                .build(),
            TermsAgreement.builder()
                .code("ELECTRONIC_FINANCE")
                .category("REQUIRED")
                .title("전자금융거래 이용약관")
                .isRequired(true)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.ELECTRONIC_FINANCE)
                .build(),
            TermsAgreement.builder()
                .code("MARKETING")
                .category("OPTIONAL")
                .title("광고성 정보 수신 동의")
                .isRequired(false)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.MARKETING)
                .build(),
            TermsAgreement.builder()
                .code("LOCATION")
                .category("OPTIONAL")
                .title("위치정보 이용 동의")
                .isRequired(false)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.LOCATION)
                .build(),
            TermsAgreement.builder()
                .code("REFUND_POLICY")
                .category("POLICY")
                .title("환불 정책 안내")
                .isRequired(false)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.REFUND_POLICY)
                .build(),
            TermsAgreement.builder()
                .code("POINT_POLICY")
                .category("POLICY")
                .title("포인트 운영 정책")
                .isRequired(false)
                .version("1.0")
                .isActive(false) // [포인트 종료 2026-10]
                .content(TermsContent.POINT_POLICY)
                .build(),
            TermsAgreement.builder()
                .code("COUPON_POLICY")
                .category("POLICY")
                .title("쿠폰 운영 정책")
                .isRequired(false)
                .version("1.0")
                .isActive(true)
                .content(TermsContent.COUPON_POLICY)
                .build()));
  }
}

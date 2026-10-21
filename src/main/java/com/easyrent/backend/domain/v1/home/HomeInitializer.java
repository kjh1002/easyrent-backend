package com.easyrent.backend.domain.v1.home;

import com.easyrent.backend.domain.v1.home.repository.HomeBenefitRepository;
import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class HomeInitializer {

  private final HomeBenefitRepository homeBenefitRepository;

  @PostConstruct
  @Transactional
  public void init() {
    // [혜택 종료 2026-10] 신규 가입 첫 결제 쿠폰·포인트 적립 종료 — 홈 혜택 카드를 내린다. 시드 원문은 아래 주석으로 보존.
    homeBenefitRepository.deactivateByTitle("첫 결제 수수료 0원");
    homeBenefitRepository.deactivateByTitle("결제한 수수료의 1% 포인트 적립");

    if (homeBenefitRepository.count() > 0) {
      return;
    }

    homeBenefitRepository.saveAll(
        List.of(
            // HomeBenefit.builder()
            //     .iconUrl("https://easyrent.example.com/ad/calendar-icon.svg")
            //     .title("첫 결제 수수료 0원")
            //     .description("지금 바로 시작해보세요")
            //     .isActive(true)
            //     .displayOrder(1)
            //     .build(),
            // HomeBenefit.builder()
            //     .iconUrl("https://easyrent.example.com/ad/calendar-icon.svg")
            //     .title("결제한 수수료의 1% 포인트 적립")
            //     .description("다음 결제 때 수수료로 쓸 수 있어요")
            //     .isActive(true)
            //     .displayOrder(2)
            //     .build()
            ));
  }
}

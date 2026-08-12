package com.easyrent.backend.domain.v1.home;

import com.easyrent.backend.domain.v1.home.entity.HomeBenefit;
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
    if (homeBenefitRepository.count() > 0) {
      return;
    }

    homeBenefitRepository.saveAll(
        List.of(
            HomeBenefit.builder()
                .iconUrl("https://easyrent.example.com/ad/calendar-icon.svg")
                .title("첫 달 월세 수수료 0원")
                .description("지금 바로 시작해보세요")
                .isActive(true)
                .displayOrder(1)
                .build(),
            HomeBenefit.builder()
                .iconUrl("https://easyrent.example.com/ad/calendar-icon.svg")
                .title("모든 카드 무이자 할부")
                .description("최대 6개월까지")
                .isActive(true)
                .displayOrder(2)
                .build(),
            HomeBenefit.builder()
                .iconUrl("https://easyrent.example.com/ad/calendar-icon.svg")
                .title("결제할 때마다 포인트 적립")
                .description("최대 1% 적립 혜택")
                .isActive(true)
                .displayOrder(3)
                .build()));
  }
}

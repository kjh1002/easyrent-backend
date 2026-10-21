package com.easyrent.backend.domain.v1.home;

import com.easyrent.backend.domain.v1.home.repository.BenefitEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * 혜택존 이벤트 카드 시드 — 빈 DB 에만 넣는다(운영 중 문구는 DB 에서 관리).
 *
 * <p>문구는 수수료·혜택 정책(2026-10-04) 기준: 실제로 지급되는 혜택만 안내한다. iconUrl 의 짧은 키(party, ticket)는 프론트 번들 아이콘으로
 * 매핑된다(EventGroup).
 */
@Component
@RequiredArgsConstructor
public class BenefitEventInitializer implements CommandLineRunner {

  private final BenefitEventRepository benefitEventRepository;

  @Override
  public void run(String... args) {
    // [혜택 종료 2026-10] 친구 초대 이벤트·신규 가입 첫 결제 쿠폰이 종료되어 시드를 넣지 않고, 기존 행은 비활성화한다.
    // 아래 주석은 종료 전 시드 원문(복구용).
    benefitEventRepository.deactivateAll();
  }

  //   @Override
  //   public void run(String... args) {
  //     if (benefitEventRepository.count() > 0) {
  //       return;
  //     }
  //     benefitEventRepository.saveAll(
  //         List.of(
  //             BenefitEvent.builder()
  //                 .iconUrl("party")
  //                 .title("친구 초대 이벤트")
  //                 .description("친구 첫 결제 시 2,000P + 친구는 1% 할인")
  //                 .badge("상시 진행")
  //                 .link("/benefit/invite")
  //                 .displayOrder(1)
  //                 .isActive(true)
  //                 .build(),
  //             BenefitEvent.builder()
  //                 .iconUrl("ticket")
  //                 .title("첫 결제 수수료 0원")
  //                 .description("신규 가입 시 첫 결제 수수료 2.9% 할인 쿠폰")
  //                 .badge("상시 진행")
  //                 .link("/benefit/coupon")
  //                 .displayOrder(2)
  //                 .isActive(true)
  //                 .build()));
  //   }
  // }
}

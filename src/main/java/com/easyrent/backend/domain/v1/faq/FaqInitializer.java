package com.easyrent.backend.domain.v1.faq;

import com.easyrent.backend.domain.v1.faq.entity.Faq;
import com.easyrent.backend.domain.v1.faq.repository.FaqRepository;
import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class FaqInitializer {

  private final FaqRepository faqRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (faqRepository.count() > 0) {
      return;
    }

    faqRepository.saveAll(
        List.of(
            Faq.builder()
                .categoryCode("PAYMENT")
                .categoryName("결제")
                .title("카드로 월세 결제 가능한가요?")
                .content("네, 이지렌트에서는 신용/체크카드로 월세를 결제할 수 있습니다. 다만, 카드사에 따라 수수료가 발생할 수 있습니다.")
                .sortOrder(1)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("PAYMENT")
                .categoryName("결제")
                .title("결제 취소는 언제까지 가능한가요?")
                .content("송금 전까지는 결제 취소가 가능합니다. 송금이 완료된 이후에는 취소가 불가능하니 유의해 주세요.")
                .sortOrder(2)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("SERVICE")
                .categoryName("서비스")
                .title("서비스 이용료는 얼마인가요?")
                .content("서비스 이용료는 결제 금액의 4.4%입니다. 이벤트 기간이나 쿠폰 사용 시 할인될 수 있습니다.")
                .sortOrder(1)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("ACCOUNT")
                .categoryName("계정")
                .title("회원 탈퇴는 어떻게 하나요?")
                .content("마이페이지 > 설정 > 회원 탈퇴 메뉴에서 진행하실 수 있습니다.")
                .sortOrder(1)
                .active(true)
                .build()));
  }
}

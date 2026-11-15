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
                .content(
                    "네, 이지렌트에서는 신용·체크카드로 월세를 결제할 수 있습니다. 결제 시 수수료(일반정산 2.9%, 선정산 3.9%, 부가세 별도)가 부과됩니다.")
                .sortOrder(1)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("PAYMENT")
                .categoryName("결제")
                .title("결제 취소는 언제까지 가능한가요?")
                .content(
                    "일반정산 건은 납부일 전날 23:00까지 취소할 수 있습니다. 선정산 건과 납부일 당일·송금이 시작된 건은 취소할 수 없습니다. PG사 사정으로 취소가 즉시 처리되지 않으면 취소 요청으로 접수되며, PG사 정책에 따라 영업일 기준 3~5일 소요될 수 있습니다.")
                .sortOrder(2)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("SERVICE")
                .categoryName("서비스")
                .title("서비스 이용료는 얼마인가요?")
                .content("수수료는 일반정산 2.9%, 선정산 3.9%이며 부가세 10%가 별도로 붙습니다. 쿠폰을 사용하면 수수료율이 낮아집니다.")
                .sortOrder(1)
                .active(true)
                .build(),
            Faq.builder()
                .categoryCode("ACCOUNT")
                .categoryName("계정")
                .title("회원 탈퇴는 어떻게 하나요?")
                .content("마이페이지 > 내정보 > 회원탈퇴에서 진행하실 수 있습니다.")
                .sortOrder(1)
                .active(true)
                .build()));
  }
}

package com.easyrent.backend.domain.v1.payment.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PaymentCardApprovalTest {

  @Test
  @DisplayName("다날 카드 승인 응답의 카드번호·카드사·승인번호·할부를 결제에 저장한다")
  void storesCardApproval() throws Exception {
    DanalConfirmResponse res =
        new ObjectMapper()
            .readValue(
                "{\"code\":\"SUCCESS\",\"cardName\":\"신한카드\",\"cardNo\":\"1234-56**-****-7890\","
                    + "\"approveNo\":\"30012345\",\"installmentMonths\":\"03\",\"userName\":\"x\"}",
                DanalConfirmResponse.class);
    Payment payment = Payment.builder().orderId("o").build();

    payment.applyCardApproval(
        res.getCardNo(), res.getCardName(), res.getApproveNo(), res.getInstallmentMonths());
    payment.applyCardApproval(null, " ", null, "일시불");

    assertThat(payment.getCardNumber()).isEqualTo("1234-56**-****-7890");
    assertThat(payment.getCardCompany()).isEqualTo("신한카드");
    assertThat(payment.getApprovalNumber()).isEqualTo("30012345");
    assertThat(payment.getInstallmentMonths()).isEqualTo(3);
  }
}

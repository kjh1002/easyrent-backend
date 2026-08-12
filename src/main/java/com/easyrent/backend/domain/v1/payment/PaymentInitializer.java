package com.easyrent.backend.domain.v1.payment;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@DependsOn("contractInitializer")
@RequiredArgsConstructor
public class PaymentInitializer {

  private final PaymentRepository paymentRepository;
  private final UserRepository userRepository;
  private final ContractRepository contractRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (paymentRepository.count() > 0) {
      return;
    }

    User user = userRepository.findByEmail("seed-user@example.com").orElse(null);
    if (user == null) {
      return;
    }

    // 첫 번째 계약(Active) 가져오기
    List<Contract> contracts = contractRepository.findAll(); // 단순화를 위해 모두 가져옴
    Contract activeContract =
        contracts.stream()
            .filter(c -> c.getUser().getId().equals(user.getId()))
            .findFirst()
            .orElse(null);

    if (activeContract == null) {
      return;
    }

    Payment payment1 =
        Payment.builder()
            .user(user)
            .contract(activeContract)
            .orderId(UUID.randomUUID().toString())
            .orderName("1월 월세")
            .baseAmount(new BigDecimal("500000"))
            .fee(new BigDecimal("22000"))
            .finalAmount(new BigDecimal("522000")) // base + fee
            .build();

    payment1.setMethod(PaymentMethod.CARD);
    payment1.setStatus(PaymentStatus.COMPLETED);
    payment1.setApprovedAt(LocalDateTime.now().minusMonths(1));

    Payment payment2 =
        Payment.builder()
            .user(user)
            .contract(activeContract)
            .orderId(UUID.randomUUID().toString())
            .orderName("2월 월세")
            .baseAmount(new BigDecimal("500000"))
            .fee(new BigDecimal("22000"))
            .finalAmount(new BigDecimal("522000"))
            .build();

    payment2.setMethod(PaymentMethod.CARD);
    payment2.setStatus(PaymentStatus.PENDING);

    paymentRepository.saveAll(List.of(payment1, payment2));
  }
}

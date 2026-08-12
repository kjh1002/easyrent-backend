package com.easyrent.backend.domain.v1.contract;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@DependsOn("userInitializer")
@RequiredArgsConstructor
public class ContractInitializer {

  private final ContractRepository contractRepository;
  private final UserRepository userRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (contractRepository.count() > 0) {
      return;
    }

    User user = userRepository.findByEmail("seed-user@example.com").orElse(null);
    if (user == null) {
      return;
    }

    Contract activeContract =
        Contract.builder()
            .user(user)
            .tenantName("김철수")
            .landlordName("박집주")
            .landlordPhone("010-1111-2222")
            .landlordBankName("신한은행")
            .landlordAccountNumber("110-123-456789")
            .propertyAddress("서울특별시 강남구 테헤란로 123, 101호")
            .propertyAddressAlias("우리집")
            .isCorporate(false)
            .propertyType("OFFICETEL")
            .rentAmount(new BigDecimal("500000"))
            .managementFee(new BigDecimal("50000"))
            .contractRentAmount(new BigDecimal("500000"))
            .paymentType(PaymentType.RECURRING)
            .paymentDay(25)
            .contractFileUrl("https://example.com/contract.pdf")
            .build();

    activeContract.setNextPaymentDate(LocalDate.now().plusDays(5)); // 예시
    activeContract.setStatus(ContractStatus.SCHEDULED);
    activeContract.setAutoRenewal(true);

    Contract pendingContract =
        Contract.builder()
            .user(user)
            .tenantName("김철수")
            .landlordName("이건물")
            .landlordPhone("010-3333-4444")
            .landlordBankName("국민은행")
            .landlordAccountNumber("123456-01-123456")
            .propertyAddress("경기도 성남시 분당구 판교로 456, 202호")
            .propertyAddressAlias("회사 근처")
            .isCorporate(false)
            .propertyType("APARTMENT")
            .rentAmount(new BigDecimal("800000"))
            .managementFee(new BigDecimal("100000"))
            .contractRentAmount(new BigDecimal("800000"))
            .paymentType(PaymentType.RECURRING)
            .paymentDay(1)
            .contractFileUrl("https://example.com/contract2.pdf")
            .build();

    pendingContract.setStatus(ContractStatus.REGISTERED);
    pendingContract.setAutoRenewal(false);

    contractRepository.saveAll(List.of(activeContract, pendingContract));
  }
}

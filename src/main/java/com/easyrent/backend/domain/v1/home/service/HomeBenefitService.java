package com.easyrent.backend.domain.v1.home.service;

import com.easyrent.backend.domain.v1.home.dto.BenefitResponse;
import com.easyrent.backend.domain.v1.home.entity.HomeBenefit;
import com.easyrent.backend.domain.v1.home.repository.HomeBenefitRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeBenefitService {

  private final HomeBenefitRepository homeBenefitRepository;

  /** 활성화된 혜택 목록 조회 */
  public List<BenefitResponse> getActiveBenefits() {
    List<HomeBenefit> benefits = homeBenefitRepository.findByIsActiveTrueOrderByDisplayOrderAsc();
    return benefits.stream()
        .map(b -> new BenefitResponse(b.getId(), b.getIconUrl(), b.getTitle(), b.getDescription()))
        .toList();
  }
}

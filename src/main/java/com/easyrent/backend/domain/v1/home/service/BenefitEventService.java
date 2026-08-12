package com.easyrent.backend.domain.v1.home.service;

import com.easyrent.backend.domain.v1.home.dto.BenefitEventResponse;
import com.easyrent.backend.domain.v1.home.entity.BenefitEvent;
import com.easyrent.backend.domain.v1.home.repository.BenefitEventRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BenefitEventService {

  private final BenefitEventRepository benefitEventRepository;

  public List<BenefitEventResponse> getActiveBenefitEvents() {
    List<BenefitEvent> events = benefitEventRepository.findByIsActiveTrueOrderByDisplayOrderAsc();
    return events.stream()
        .map(
            event ->
                BenefitEventResponse.builder()
                    .id(event.getId())
                    .iconUrl(event.getIconUrl())
                    .title(event.getTitle())
                    .description(event.getDescription())
                    .badge(event.getBadge())
                    .link(event.getLink())
                    .build())
        .toList();
  }
}

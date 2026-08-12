package com.easyrent.backend.domain.v1.contract.service;

import com.easyrent.backend.domain.v1.contract.dto.request.SaveDraftStepRequest;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractDraftResponse;
import com.easyrent.backend.domain.v1.contract.entity.ContractDraft;
import com.easyrent.backend.domain.v1.contract.repository.ContractDraftRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ContractDraftService {

  private final ContractDraftRepository contractDraftRepository;
  private final UserRepository userRepository;

  /** 작성 중인 계약 Draft 조회 */
  public ContractDraftResponse getDraft(Long userId) {
    return contractDraftRepository
        .findByUserId(userId)
        .map(ContractDraftResponse::from)
        .orElse(null);
  }

  /** 새 Draft 생성 */
  @Transactional
  public ContractDraftResponse createDraft(Long userId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    // 기존 Draft가 있으면 삭제
    contractDraftRepository.deleteByUserId(userId);

    ContractDraft draft = ContractDraft.builder().user(user).currentStep(0).build();

    ContractDraft saved = contractDraftRepository.save(draft);
    return ContractDraftResponse.from(saved);
  }

  /** Draft 단계별 저장 */
  @Transactional
  public ContractDraftResponse saveDraftStep(Long userId, SaveDraftStepRequest request) {
    // Draft가 없으면 자동 생성 (UX 개선 + 에러 방지)
    ContractDraft draft =
        contractDraftRepository
            .findByUserId(userId)
            .orElseGet(
                () -> {
                  User user =
                      userRepository
                          .findById(userId)
                          .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

                  // 기존 Draft 삭제 후 새로 생성 (데이터 일관성 보장)
                  contractDraftRepository.deleteByUserId(userId);

                  ContractDraft newDraft =
                      ContractDraft.builder().user(user).currentStep(0).build();

                  return contractDraftRepository.save(newDraft);
                });

    draft.updateStep(request.getStep(), request.getStepData());
    return ContractDraftResponse.from(draft);
  }

  /** Draft 삭제 */
  @Transactional
  public void deleteDraft(Long userId) {
    contractDraftRepository.deleteByUserId(userId);
  }
}

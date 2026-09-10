package com.easyrent.backend.domain.v1.payment.repository;

import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest.TransferStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRequestRepository extends JpaRepository<TransferRequest, Long> {

  Optional<TransferRequest> findByBigsRequestIdAndClientNote(
      String bigsRequestId, String clientNote);

  List<TransferRequest> findByBigsRequestId(String bigsRequestId);

  boolean existsByBigsRequestId(String bigsRequestId);

  /** 결제에 대해 아직 살아있는(등록 대기/성공) 이체가 있는지 — 중복 등록 방지용. */
  boolean existsByPaymentIdAndStatusIn(Long paymentId, List<TransferStatus> statuses);

  List<TransferRequest> findByPaymentIdOrderByIdDesc(Long paymentId);
}

package com.easyrent.backend.domain.v1.contract.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 계약서 파일 버전 이력.
 *
 * <p>계약서가 업데이트되어도 기존 이미지는 OCI에 유지되며, 관리자 페이지에서 모든 버전 조회 가능.
 */
@Entity
@Table(name = "contract_file_versions")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContractFileVersion extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "contract_id", nullable = false)
  private Contract contract;

  /** OCI에 저장된 계약서 파일 URL */
  @Column(nullable = false, length = 500, name = "file_url")
  private String fileUrl;

  /** 버전 순서 (1, 2, 3...) - 최신이 가장 큰 값 */
  @Column(nullable = false, name = "version_number")
  private Integer versionNumber;

  @Builder
  public ContractFileVersion(Contract contract, String fileUrl, Integer versionNumber) {
    this.contract = contract;
    this.fileUrl = fileUrl;
    this.versionNumber = versionNumber;
  }
}

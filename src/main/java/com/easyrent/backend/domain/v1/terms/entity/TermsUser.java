package com.easyrent.backend.domain.v1.terms.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "TermsUser")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TermsUser extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "users_id")
  private User user;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "terms_agreements_id")
  private TermsAgreement termsAgreement;

  @Column(nullable = false, name = "agreed_at")
  private LocalDateTime agreedAt;

  @Column(nullable = false, name = "agree")
  private Boolean agree;

  @Builder
  public TermsUser(
      User user, TermsAgreement termsAgreement, LocalDateTime agreedAt, Boolean agree) {
    this.user = user;
    this.termsAgreement = termsAgreement;
    this.agreedAt = agreedAt;
    this.agree = agree;
  }
}

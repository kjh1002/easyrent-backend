package com.easyrent.backend.domain.v1.admin.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "complexes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Complex extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 100)
  private String name;

  @Column(length = 255)
  private String address;

  public Complex(String name, String address) {
    this.name = name;
    this.address = address;
  }

  public void update(String name, String address) {
    this.name = name;
    this.address = address;
  }
}

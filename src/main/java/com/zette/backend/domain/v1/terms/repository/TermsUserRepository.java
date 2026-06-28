package com.zette.backend.domain.v1.terms.repository;

import com.zette.backend.domain.v1.terms.entity.TermsUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TermsUserRepository extends JpaRepository<TermsUser, Integer> {}

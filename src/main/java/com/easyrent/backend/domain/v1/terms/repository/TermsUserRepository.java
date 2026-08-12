package com.easyrent.backend.domain.v1.terms.repository;

import com.easyrent.backend.domain.v1.terms.entity.TermsUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TermsUserRepository extends JpaRepository<TermsUser, Integer> {}

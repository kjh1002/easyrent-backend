package com.easyrent.backend.domain.v1.faq.repository;

import com.easyrent.backend.domain.v1.faq.entity.Faq;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FaqRepository extends JpaRepository<Faq, Long> {

  List<Faq> findByActiveTrueOrderByCategoryCodeAscSortOrderAscIdAsc();
}

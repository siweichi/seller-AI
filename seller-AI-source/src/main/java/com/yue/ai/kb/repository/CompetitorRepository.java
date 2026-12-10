package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.CompetitorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** 竞品主数据仓储。 */
public interface CompetitorRepository extends JpaRepository<CompetitorEntity, String> {

    /** 按 ASIN 精确查询。 */
    Optional<CompetitorEntity> findByAsin(String asin);

    /** 页面下拉框：按 ASIN 排序。 */
    List<CompetitorEntity> findAllByOrderByAsinAsc();
}

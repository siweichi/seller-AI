package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.CompetitorKeywordEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 竞品关键词仓储。 */
public interface CompetitorKeywordRepository extends JpaRepository<CompetitorKeywordEntity, Long> {

    /** 按搜索量倒序返回竞品关键词。 */
    List<CompetitorKeywordEntity> findAllByAsinOrderBySearchVolumeDesc(String asin);
}

package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.BrandSellingPointEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 品牌卖点仓储：按品牌 + 优先级读取结构化话术。 */
public interface BrandSellingPointRepository extends JpaRepository<BrandSellingPointEntity, Long> {

    /** 按优先级升序返回品牌卖点，数字越小越靠前。 */
    List<BrandSellingPointEntity> findAllByBrandOrderByPriorityAsc(String brand);
}

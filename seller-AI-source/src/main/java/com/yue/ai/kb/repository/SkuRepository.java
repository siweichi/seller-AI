package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.SkuEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** SKU 主数据仓储，供 Listing 工具与页面下拉框使用。 */
public interface SkuRepository extends JpaRepository<SkuEntity, String> {

    /** 按 SKU 编码精确查询工具入参。 */
    Optional<SkuEntity> findBySku(String sku);

    /** 页面下拉框：只展示在售 SKU。 */
    List<SkuEntity> findAllByStatusOrderBySkuAsc(String status);
}

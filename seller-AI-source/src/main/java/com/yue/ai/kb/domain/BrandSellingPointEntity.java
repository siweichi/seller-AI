package com.yue.ai.kb.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 品牌标准卖点：品牌话术库的结构化版本。
 *
 * <p>每条卖点都带"证据"和"优先级"，模型写文案时只能引用这里存在的卖点，
 * 证据字段用于回答"为什么这么写"，优先级用于决定五点描述里的顺序。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "brand_selling_point")
public class BrandSellingPointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 品牌名，与 listing_sku.brand 对应。 */
    @Column(nullable = false, length = 64)
    private String brand;

    /** 标准卖点短语，例如"精工结构"。 */
    @Column(nullable = false, length = 200)
    private String sellingPoint;

    /** 支撑证据，例如"碳钢框架 + 喷塑工艺"。 */
    @Column(length = 500)
    private String proof;

    /** 数值越小越优先进入文案。 */
    private Integer priority;

    /** 语气要求，例如"专业克制"。 */
    @Column(length = 100)
    private String tone;

    /** 适用类目；ALL 表示通用。 */
    @Column(length = 64)
    private String applicableCategory;
}

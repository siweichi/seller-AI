package com.yue.ai.kb.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Listing 文案助手使用的自家 SKU 主数据。
 *
 * <p>这张表刻意只放"可用于文案的事实字段"：材质、尺寸、包装、标准卖点。
 * 模型不能自己编参数，所有参数都要能通过 sku 反查到这条记录。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "listing_sku")
public class SkuEntity {

    /** SKU 编码，业务主键，例如 LS-2026-081。 */
    @Id
    @Column(nullable = false, length = 64)
    private String sku;

    /** 面向运营的商品名称。 */
    @Column(nullable = false, length = 200)
    private String productName;

    /** 品牌，用于关联品牌话术表。 */
    @Column(length = 64)
    private String brand;

    /** 类目，用于检索同类目竞品。 */
    @Column(length = 64)
    private String category;

    /** 站点，例如 US / UK。 */
    @Column(length = 16)
    private String marketplace;

    /** 当前售价，仅作参考，不作为文案承诺。 */
    private Double price;

    /** 币种，例如 USD。 */
    @Column(length = 16)
    private String currency;

    /** 材质。 */
    @Column(length = 200)
    private String material;

    /** 尺寸。 */
    @Column(length = 200)
    private String dimensions;

    /** 净重。 */
    @Column(length = 100)
    private String weight;

    /** 包装清单。 */
    @Column(length = 500)
    private String packageContents;

    /** 已确认的核心卖点，分号分隔。 */
    @Column(length = 1000)
    private String coreFeatures;

    /** 状态：ACTIVE / DRAFT。 */
    @Column(length = 20)
    private String status;

    /** 数据创建时间。 */
    private LocalDateTime createdAt;
}

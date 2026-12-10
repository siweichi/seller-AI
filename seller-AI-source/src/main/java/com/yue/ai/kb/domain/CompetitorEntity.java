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
 * 竞品主数据：模拟卖家精灵 MCP 返回的竞品快照。
 *
 * <p>真实项目里这张表可以定时从卖家精灵 API / MCP 结果落库；
 * 当前先用伪造数据跑通 Listing 对比链路。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "listing_competitor")
public class CompetitorEntity {

    /** 竞品 ASIN，业务主键。 */
    @Id
    @Column(nullable = false, length = 64)
    private String asin;

    /** 竞品标题。 */
    @Column(length = 500)
    private String productName;

    /** 竞品品牌。 */
    @Column(length = 64)
    private String brand;

    /** 竞品类目。 */
    @Column(length = 64)
    private String category;

    /** 站点。 */
    @Column(length = 16)
    private String marketplace;

    /** 售价。 */
    private Double price;

    /** 星级评分。 */
    private Double rating;

    /** 评论数。 */
    private Integer reviewCount;

    /** 竞品五点描述原文，分号分隔。 */
    @Column(length = 3000)
    private String bullets;

    /** 从好评中归纳出的主要卖点，分号分隔。 */
    @Column(length = 1000)
    private String mainSellingPoints;

    /** 从差评中归纳出的痛点，分号分隔。 */
    @Column(length = 1000)
    private String weaknessSummary;

    /** 数据快照时间。 */
    private LocalDateTime snapshotAt;
}

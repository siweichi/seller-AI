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
 * 竞品关键词：模拟卖家精灵关键词反查结果。
 *
 * <p>searchVolume / purchaseRate / suggestionBid 都是演示数据，
 * 真实数据接入后保持字段语义不变即可。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "competitor_keyword")
public class CompetitorKeywordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联竞品 ASIN。 */
    @Column(nullable = false, length = 64)
    private String asin;

    /** 关键词。 */
    @Column(nullable = false, length = 200)
    private String keyword;

    /** 月搜索量。 */
    private Integer searchVolume;

    /** 购买率，0~1。 */
    private Double purchaseRate;

    /** 建议竞价，单位 USD。 */
    private Double suggestionBid;

    /** 数据来源标记，例如 sellersprite-mcp。 */
    @Column(length = 64)
    private String source;
}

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

import java.time.LocalDate;

/**
 * 竞品评论样本：模拟卖家精灵 MCP 返回的公开评论。
 *
 * <p>好评与差评都保留主题标签，便于模型把"买家原话"和"卖点/痛点"对应起来，
 * 而不是只看到一堆原文后自由发挥。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "competitor_review")
public class CompetitorReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联竞品 ASIN。 */
    @Column(nullable = false, length = 64)
    private String asin;

    /** 星级，1~5。 */
    private Integer rating;

    /** 评论原文。 */
    @Column(length = 2000)
    private String content;

    /** 归纳主题，例如"收纳整齐"或"尺寸不合"。 */
    @Column(length = 100)
    private String theme;

    /** 有帮助票数，用于排序。 */
    private Integer helpfulVotes;

    /** 评论日期。 */
    private LocalDate reviewDate;
}

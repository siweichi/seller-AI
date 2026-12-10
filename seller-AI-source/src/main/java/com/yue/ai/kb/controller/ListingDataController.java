package com.yue.ai.kb.controller;

import com.yue.ai.kb.domain.BrandSellingPointEntity;
import com.yue.ai.kb.domain.CompetitorEntity;
import com.yue.ai.kb.domain.CompetitorKeywordEntity;
import com.yue.ai.kb.domain.CompetitorReviewEntity;
import com.yue.ai.kb.domain.SkuEntity;
import com.yue.ai.kb.repository.BrandSellingPointRepository;
import com.yue.ai.kb.repository.CompetitorKeywordRepository;
import com.yue.ai.kb.repository.CompetitorRepository;
import com.yue.ai.kb.repository.CompetitorReviewRepository;
import com.yue.ai.kb.repository.SkuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Listing 演示数据查询接口：给前端下拉框和上下文面板提供 SKU、品牌卖点、竞品数据。
 */
@RestController
@RequestMapping("/api/listing")
@RequiredArgsConstructor
public class ListingDataController {

    private final SkuRepository skuRepository;
    private final BrandSellingPointRepository brandPointRepository;
    private final CompetitorRepository competitorRepository;
    private final CompetitorKeywordRepository keywordRepository;
    private final CompetitorReviewRepository reviewRepository;

    /** 在售 SKU 列表。 */
    @GetMapping("/skus")
    public List<SkuEntity> skus() {
        return skuRepository.findAllByStatusOrderBySkuAsc("ACTIVE");
    }

    /** 单个 SKU。 */
    @GetMapping("/skus/{sku}")
    public SkuEntity sku(@PathVariable String sku) {
        return skuRepository.findBySku(sku.toUpperCase()).orElseThrow();
    }

    /** 品牌卖点。 */
    @GetMapping("/brand-points")
    public List<BrandSellingPointEntity> brandPoints(
            @RequestParam(defaultValue = "SIWEICHI") String brand) {
        return brandPointRepository.findAllByBrandOrderByPriorityAsc(brand.toUpperCase());
    }

    /** 竞品列表。 */
    @GetMapping("/competitors")
    public List<CompetitorEntity> competitors() {
        return competitorRepository.findAllByOrderByAsinAsc();
    }

    /** 竞品详情：主数据 + 关键词 + 评论。 */
    @GetMapping("/competitors/{asin}")
    public Map<String, Object> competitorDetail(@PathVariable String asin) {
        String key = asin.toUpperCase();
        CompetitorEntity c = competitorRepository.findByAsin(key).orElseThrow();
        return Map.of(
                "competitor", c,
                "keywords", keywordRepository.findAllByAsinOrderBySearchVolumeDesc(key),
                "positiveReviews", reviewRepository.findAllByAsinAndRatingGreaterThanEqualOrderByHelpfulVotesDesc(key, 4),
                "negativeReviews", reviewRepository.findAllByAsinAndRatingLessThanEqualOrderByHelpfulVotesDesc(key, 3)
        );
    }

    /** 竞品关键词，供前端单独展示。 */
    @GetMapping("/competitors/{asin}/keywords")
    public List<CompetitorKeywordEntity> keywords(@PathVariable String asin) {
        return keywordRepository.findAllByAsinOrderBySearchVolumeDesc(asin.toUpperCase());
    }

    /** 竞品评论，供前端单独展示。 */
    @GetMapping("/competitors/{asin}/reviews")
    public List<CompetitorReviewEntity> reviews(@PathVariable String asin) {
        String key = asin.toUpperCase();
        List<CompetitorReviewEntity> result = new java.util.ArrayList<>(
                reviewRepository.findAllByAsinAndRatingGreaterThanEqualOrderByHelpfulVotesDesc(key, 4));
        result.addAll(reviewRepository.findAllByAsinAndRatingLessThanEqualOrderByHelpfulVotesDesc(key, 3));
        return result;
    }
}

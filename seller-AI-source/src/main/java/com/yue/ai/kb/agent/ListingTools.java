package com.yue.ai.kb.agent;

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
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Listing 文案助手的业务工具集。
 *
 * <p>只暴露四个工具：自家 SKU、品牌卖点、竞品洞察、合规校验。
 * 所有数据来自 PostgreSQL 演示表，模型拿到的是事实，不允许自行补参数。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ListingTools {

    private final ObjectMapper objectMapper;
    private final SkuRepository skuRepository;
    private final BrandSellingPointRepository brandPointRepository;
    private final CompetitorRepository competitorRepository;
    private final CompetitorKeywordRepository keywordRepository;
    private final CompetitorReviewRepository reviewRepository;

    /** 查询自家 SKU 事实参数，生成文案前必须先核对。 */
    @Tool(name = "get_sku_profile", description = "查询指定 SKU 的基本属性、材质、尺寸、包装和已确认卖点。生成 Listing 前必须先调用，禁止编造参数。")
    public String getSkuProfile(
            @ToolParam(description = "SKU 编码，例如 LS-2026-081", required = true) String sku) {
        long start = System.currentTimeMillis();
        String key = sku == null ? "" : sku.trim().toUpperCase();
        log.info("[TOOL-CALL] get_sku_profile params={{sku={}}}", key);
        SkuEntity entity = skuRepository.findBySku(key).orElse(null);
        log.info("[DB-QUERY] SkuRepository.findBySku sku={} hit={} costMs={}", key, entity != null,
                System.currentTimeMillis() - start);
        if (entity == null) {
            log.warn("[TOOL-RESULT] get_sku_profile NOT_FOUND sku={} costMs={}", key,
                    System.currentTimeMillis() - start);
            return json(map("found", false, "sku", key, "message", "未找到该 SKU，禁止继续生成文案"));
        }
        log.info("[TOOL-RESULT] get_sku_profile sku={} product={} costMs={}", key,
                entity.getProductName(), System.currentTimeMillis() - start);
        return json(map(
                "found", true,
                "sku", entity.getSku(),
                "productName", entity.getProductName(),
                "brand", entity.getBrand(),
                "category", entity.getCategory(),
                "marketplace", entity.getMarketplace(),
                "price", entity.getPrice(),
                "currency", entity.getCurrency(),
                "material", entity.getMaterial(),
                "dimensions", entity.getDimensions(),
                "weight", entity.getWeight(),
                "packageContents", entity.getPackageContents(),
                "coreFeatures", entity.getCoreFeatures(),
                "status", entity.getStatus()
        ));
    }

    /** 查询品牌标准卖点与证据。 */
    @Tool(name = "get_brand_selling_points", description = "查询品牌标准卖点、支撑证据和语气要求，用于写出符合品牌调性的文案。")
    public String getBrandSellingPoints(
            @ToolParam(description = "品牌名称，例如 SIWEICHI", required = true) String brand) {
        long start = System.currentTimeMillis();
        String key = brand == null ? "" : brand.trim().toUpperCase();
        log.info("[TOOL-CALL] get_brand_selling_points params={{brand={}}}", key);
        List<Map<String, Object>> points = new ArrayList<>();
        for (BrandSellingPointEntity p : brandPointRepository.findAllByBrandOrderByPriorityAsc(key)) {
            points.add(map(
                    "sellingPoint", p.getSellingPoint(),
                    "proof", p.getProof(),
                    "priority", p.getPriority(),
                    "tone", p.getTone(),
                    "applicableCategory", p.getApplicableCategory()
            ));
        }
        log.info("[DB-QUERY] BrandSellingPointRepository.findByBrand brand={} rows={} costMs={}",
                key, points.size(), System.currentTimeMillis() - start);
        log.info("[TOOL-RESULT] get_brand_selling_points brand={} points={} costMs={}", key,
                points.size(), System.currentTimeMillis() - start);
        return json(map("brand", key, "points", points));
    }

    /** 查询竞品五点、关键词、好评主题和差评痛点。 */
    @Tool(name = "get_competitor_insights", description = "查询竞品 ASIN 的五点描述、关键词、好评主题和差评痛点，用于竞品对比与差异化文案。")
    public String getCompetitorInsights(
            @ToolParam(description = "竞品 ASIN，例如 B0C8X1Q2MZ", required = true) String asin) {
        long start = System.currentTimeMillis();
        String key = asin == null ? "" : asin.trim().toUpperCase();
        log.info("[TOOL-CALL] get_competitor_insights params={{asin={}}}", key);
        CompetitorEntity c = competitorRepository.findByAsin(key).orElse(null);
        log.info("[DB-QUERY] CompetitorRepository.findByAsin asin={} hit={} costMs={}", key, c != null,
                System.currentTimeMillis() - start);
        if (c == null) {
            log.warn("[TOOL-RESULT] get_competitor_insights NOT_FOUND asin={} costMs={}", key,
                    System.currentTimeMillis() - start);
            return json(map("found", false, "asin", key, "message", "未找到该竞品数据"));
        }

        List<Map<String, Object>> keywords = new ArrayList<>();
        for (CompetitorKeywordEntity k : keywordRepository.findAllByAsinOrderBySearchVolumeDesc(key)) {
            keywords.add(map(
                    "keyword", k.getKeyword(),
                    "searchVolume", k.getSearchVolume(),
                    "purchaseRate", k.getPurchaseRate(),
                    "suggestionBid", k.getSuggestionBid(),
                    "source", k.getSource()
            ));
        }
        log.info("[DB-QUERY] CompetitorKeywordRepository.findByAsin asin={} rows={} costMs={}",
                key, keywords.size(), System.currentTimeMillis() - start);

        List<Map<String, Object>> positive = reviewMaps(
                reviewRepository.findAllByAsinAndRatingGreaterThanEqualOrderByHelpfulVotesDesc(key, 4));
        List<Map<String, Object>> negative = reviewMaps(
                reviewRepository.findAllByAsinAndRatingLessThanEqualOrderByHelpfulVotesDesc(key, 3));
        log.info("[DB-QUERY] CompetitorReviewRepository.findByAsin asin={} positive={} negative={} costMs={}",
                key, positive.size(), negative.size(), System.currentTimeMillis() - start);
        log.info("[TOOL-RESULT] get_competitor_insights asin={} keywords={} reviews={} costMs={}",
                key, keywords.size(), positive.size() + negative.size(), System.currentTimeMillis() - start);

        return json(map(
                "found", true,
                "asin", c.getAsin(),
                "productName", c.getProductName(),
                "brand", c.getBrand(),
                "category", c.getCategory(),
                "marketplace", c.getMarketplace(),
                "price", c.getPrice(),
                "rating", c.getRating(),
                "reviewCount", c.getReviewCount(),
                "bullets", c.getBullets(),
                "mainSellingPoints", c.getMainSellingPoints(),
                "weaknessSummary", c.getWeaknessSummary(),
                "keywords", keywords,
                "positiveReviews", positive,
                "negativeReviews", negative,
                "dataNote", "演示数据；真实场景应由卖家精灵 MCP 或官方 API 提供"
        ));
    }

    /** 合规校验：只做确定性的禁用词检查，结论不交给模型猜。 */
    @Tool(name = "check_listing_compliance", description = "检查 Listing 文案中的平台禁用词与夸大表述，返回命中词、风险等级和修改建议。")
    public String checkListingCompliance(
            @ToolParam(description = "待检查的 Listing 文案全文", required = true) String content,
            @ToolParam(description = "平台，例如 amazon 或 independent_site", required = false) String platform) {
        long start = System.currentTimeMillis();
        String p = platform == null || platform.isBlank() ? "amazon" : platform.toLowerCase();
        log.info("[TOOL-CALL] check_listing_compliance params={{platform={}, contentLength={}}}",
                p, content == null ? 0 : content.length());
        List<String> banned = new ArrayList<>(List.of(
                "best", "no.1", "100% safe", "guaranteed", "free gift", "fda approved",
                "史上最强", "绝对安全", "永久保修", "全网最低"
        ));
        if ("amazon".equals(p)) {
            banned.addAll(List.of("点击链接", "站内信", "review", "退款承诺"));
        }
        String lower = content == null ? "" : content.toLowerCase();
        List<String> hits = new ArrayList<>();
        for (String word : banned) {
            if (lower.contains(word.toLowerCase())) hits.add(word);
        }
        String risk = hits.isEmpty() ? "LOW" : (hits.size() >= 3 ? "HIGH" : "MEDIUM");
        log.info("[TOOL-RESULT] check_listing_compliance platform={} hits={} risk={} costMs={}",
                p, hits, risk, System.currentTimeMillis() - start);
        return json(map(
                "platform", p,
                "bannedWordsFound", hits,
                "riskLevel", risk,
                "suggestions", hits.isEmpty()
                        ? List.of("未命中常见禁用词，仍需人工复核类目规则")
                        : List.of("删除命中词", "用客观参数替代绝对化表述", "避免站外引流与索评话术"),
                "note", "仅覆盖通用规则，类目规则以平台最新政策为准"
        ));
    }

    /** 把评论实体转成模型易读的 Map 列表。 */
    private List<Map<String, Object>> reviewMaps(List<CompetitorReviewEntity> reviews) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (CompetitorReviewEntity r : reviews) {
            result.add(map(
                    "rating", r.getRating(),
                    "theme", r.getTheme(),
                    "content", r.getContent(),
                    "helpfulVotes", r.getHelpfulVotes(),
                    "reviewDate", String.valueOf(r.getReviewDate())
            ));
        }
        return result;
    }

    /** 保持 JSON 字段顺序稳定，便于模型按出现顺序理解数据。 */
    private Map<String, Object> map(Object... keyValues) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            result.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return result;
    }

    /** 序列化失败时降级为字符串，不让一次工具异常导致模型拿不到数据。 */
    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }
}

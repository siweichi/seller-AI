package com.yue.ai.kb.config;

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
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Listing 文案助手的演示数据初始化器。
 *
 * <p>只在表为空时写入，重启不会重复灌入。真实项目里把这几张表接成领星 / 卖家精灵的同步任务即可，
 * 工具层和 Agent 层不用改。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ListingDataSeeder {

    private final SkuRepository skuRepository;
    private final BrandSellingPointRepository brandPointRepository;
    private final CompetitorRepository competitorRepository;
    private final CompetitorKeywordRepository keywordRepository;
    private final CompetitorReviewRepository reviewRepository;

    /** 应用就绪后灌入 SKU、品牌卖点、竞品、关键词和评论样本。 */
    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        seedSkus();
        seedBrandPoints();
        seedCompetitors();
        seedKeywords();
        seedReviews();
        log.info("Listing 演示数据初始化完成");
    }

    private void seedSkus() {
        if (skuRepository.count() > 0) return;
        LocalDateTime now = LocalDateTime.now();
        skuRepository.saveAll(List.of(
                new SkuEntity(
                        "LS-2026-081", "可调厨房收纳架", "SIWEICHI", "厨房收纳", "US",
                        29.99, "USD", "碳钢 + 喷塑", "32 × 25 × 18 cm", "1.8 kg",
                        "架子 × 1；挂钩 × 4；说明书 × 1",
                        "层高可调；免打孔安装；适配多种柜体；挂钩可拆",
                        "ACTIVE", now),
                new SkuEntity(
                        "LS-2026-092", "加厚防滑瑜伽垫", "SIWEICHI", "健身器材", "US",
                        39.99, "USD", "TPE 环保材质", "183 × 61 × 0.8 cm", "2.4 kg",
                        "瑜伽垫 × 1；收纳带 × 1",
                        "加厚缓冲；双面防滑；易卷收纳；不含刺激性气味",
                        "ACTIVE", now),
                new SkuEntity(
                        "LS-2026-105", "桌面分区收纳盒", "HOMERA", "桌面收纳", "US",
                        19.99, "USD", "ABS 塑料", "28 × 18 × 12 cm", "0.9 kg",
                        "收纳盒 × 1；分隔片 × 3",
                        "分区可调；圆角设计；叠放稳定；易清洁",
                        "ACTIVE", now)
        ));
    }

    private void seedBrandPoints() {
        if (brandPointRepository.count() > 0) return;
        brandPointRepository.saveAll(List.of(
                new BrandSellingPointEntity(null, "SIWEICHI", "精工结构", "碳钢框架 + 均匀喷塑",
                        1, "专业克制", "ALL"),
                new BrandSellingPointEntity(null, "SIWEICHI", "易收纳", "层高可调、挂钩可拆、可叠放",
                        2, "结论先行", "厨房收纳"),
                new BrandSellingPointEntity(null, "SIWEICHI", "实测精神", "尺寸与承重以实测为准，不写夸大承诺",
                        3, "用参数说话", "ALL"),
                new BrandSellingPointEntity(null, "SIWEICHI", "适配优先", "先确认柜体净空，再选择合适尺寸",
                        4, "专业克制", "厨房收纳"),
                new BrandSellingPointEntity(null, "SIWEICHI", "稳定耐用", "加厚管材 + 防滑脚垫",
                        5, "客观描述", "ALL"),
                new BrandSellingPointEntity(null, "HOMERA", "分区可调", "3 片分隔片自由组合",
                        1, "简洁实用", "桌面收纳"),
                new BrandSellingPointEntity(null, "HOMERA", "圆角安全", "边缘圆角处理，减少磕碰",
                        2, "温和表达", "ALL"),
                new BrandSellingPointEntity(null, "HOMERA", "易清洁", "光滑表面，湿布擦拭即可",
                        3, "简洁实用", "ALL")
        ));
    }

    private void seedCompetitors() {
        if (competitorRepository.count() > 0) return;
        LocalDateTime now = LocalDateTime.now();
        competitorRepository.saveAll(List.of(
                new CompetitorEntity(
                        "B0C8X1Q2MZ", "Adjustable Cabinet Organizer Rack", "HomeEase", "厨房收纳", "US",
                        34.99, 4.6, 1820,
                        "Adjustable height; No drilling; Fits most cabinets; Easy assembly",
                        "收纳整齐; 可调节; 安装简单",
                        "尺寸不合; 结构松动; 说明不清",
                        now),
                new CompetitorEntity(
                        "B0B7Y9K4PL", "Under Sink Storage Shelf", "KitSmart", "厨房收纳", "US",
                        27.99, 4.4, 946,
                        "Under sink design; Sturdy frame; Extra hooks; Space saving",
                        "省空间; 配件丰富; 价格友好",
                        "承重不足; 挂钩易掉; 包装简陋",
                        now),
                new CompetitorEntity(
                        "B0A1Y8M2CD", "Kitchen Pantry Rack System", "Nestory", "厨房收纳", "US",
                        42.99, 4.7, 2310,
                        "Heavy duty; Multi-layer; Rust resistant; Large capacity",
                        "承重强; 大容量; 材质耐用",
                        "价格偏高; 安装费时; 体积偏大",
                        now)
        ));
    }

    private void seedKeywords() {
        if (keywordRepository.count() > 0) return;
        keywordRepository.saveAll(List.of(
                new CompetitorKeywordEntity(null, "B0C8X1Q2MZ", "adjustable cabinet rack", 18200, 0.052, 1.24, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0C8X1Q2MZ", "space saving kitchen organizer", 12600, 0.041, 0.98, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0C8X1Q2MZ", "easy install shelf", 9400, 0.036, 0.76, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0C8X1Q2MZ", "under sink storage", 22100, 0.061, 1.42, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0C8X1Q2MZ", "no drill cabinet organizer", 6800, 0.048, 0.84, "sellersprite-mcp"),

                new CompetitorKeywordEntity(null, "B0B7Y9K4PL", "under sink organizer", 24800, 0.058, 1.35, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0B7Y9K4PL", "kitchen storage rack", 19300, 0.047, 1.12, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0B7Y9K4PL", "space saving shelf", 11100, 0.039, 0.82, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0B7Y9K4PL", "cabinet organizer with hooks", 5300, 0.043, 0.69, "sellersprite-mcp"),

                new CompetitorKeywordEntity(null, "B0A1Y8M2CD", "heavy duty pantry rack", 8700, 0.064, 1.68, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0A1Y8M2CD", "kitchen pantry organizer", 15400, 0.051, 1.29, "sellersprite-mcp"),
                new CompetitorKeywordEntity(null, "B0A1Y8M2CD", "rust resistant shelf", 4200, 0.037, 0.91, "sellersprite-mcp")
        ));
    }

    private void seedReviews() {
        if (reviewRepository.count() > 0) return;
        reviewRepository.saveAll(List.of(
                new CompetitorReviewEntity(null, "B0C8X1Q2MZ", 5, "Fits my cabinet perfectly and keeps everything tidy.", "收纳整齐", 86, LocalDate.of(2026, 11, 18)),
                new CompetitorReviewEntity(null, "B0C8X1Q2MZ", 4, "Easy to install, took less than ten minutes.", "易安装", 64, LocalDate.of(2026, 11, 2)),
                new CompetitorReviewEntity(null, "B0C8X1Q2MZ", 2, "The shelf is a little too wide for my cabinet.", "尺寸不合", 52, LocalDate.of(2026, 10, 21)),
                new CompetitorReviewEntity(null, "B0C8X1Q2MZ", 3, "Works fine but the hooks feel loose.", "结构松动", 38, LocalDate.of(2026, 9, 30)),

                new CompetitorReviewEntity(null, "B0B7Y9K4PL", 5, "Great value and saves a lot of space under the sink.", "省空间", 91, LocalDate.of(2026, 11, 12)),
                new CompetitorReviewEntity(null, "B0B7Y9K4PL", 4, "The extra hooks are useful for cleaning tools.", "配件丰富", 47, LocalDate.of(2026, 10, 28)),
                new CompetitorReviewEntity(null, "B0B7Y9K4PL", 2, "Hooks fell off after two weeks.", "挂钩易掉", 73, LocalDate.of(2026, 10, 5)),
                new CompetitorReviewEntity(null, "B0B7Y9K4PL", 3, "Not as sturdy as expected for the price.", "承重不足", 41, LocalDate.of(2026, 9, 19)),

                new CompetitorReviewEntity(null, "B0A1Y8M2CD", 5, "Very solid frame and holds all my pantry items.", "承重强", 112, LocalDate.of(2026, 11, 24)),
                new CompetitorReviewEntity(null, "B0A1Y8M2CD", 5, "Material feels premium and rust resistant.", "材质耐用", 68, LocalDate.of(2026, 11, 8)),
                new CompetitorReviewEntity(null, "B0A1Y8M2CD", 2, "Took a long time to assemble.", "安装费时", 56, LocalDate.of(2026, 10, 14)),
                new CompetitorReviewEntity(null, "B0A1Y8M2CD", 3, "A bit expensive but the capacity is good.", "价格偏高", 33, LocalDate.of(2026, 9, 26))
        ));
    }
}

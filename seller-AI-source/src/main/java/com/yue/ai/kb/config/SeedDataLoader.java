package com.yue.ai.kb.config;

import com.yue.ai.kb.repository.DocumentRepository;
import com.yue.ai.kb.service.KnowledgeBaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 首次启动灌入演示知识文档，避免四个默认知识库为空导致 RAG 链路无法验证。
 *
 * <h3>为什么这样设计</h3>
 * <p>监听 {@link ApplicationReadyEvent} 而不是 {@code @PostConstruct}：前者保证应用上下文、
 * DataSource、向量库与模型客户端全部就绪后才灌入，避免依赖未初始化就被使用；
 * 用 {@code countByKbId} 判空实现幂等，重启或容器重建不会重复灌入、不会撑爆向量表。</p>
 *
 * <p>关键约束：四个库分别独立灌入、互不影响；单篇文档失败只记 {@code warn} 不抛异常，
 * 因为种子数据只是演示便利，不能因某篇文档格式问题阻断整个应用启动。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeedDataLoader {

    private final KnowledgeBaseService knowledgeBaseService;
    private final DocumentRepository documentRepository;

    /**
     * 应用就绪后依次灌入四个默认知识库的演示文档。
     *
     * <p>按业务域顺序排列（产品 -> 品牌 -> 合规 -> SOP），日志排查时更容易定位。</p>
     */
    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        // kb-product 用 v2：与 Listing 数据库 SKU（LS-2026-081 等）对齐的演示数据。
        // 旧版 product-catalog.md 里的 SKU-1001 瑜伽垫那套假数据与业务表对不上，
        // 导致 RAG 检索不到匹配依据，这里换成能真正命中产品事实的 v2 文档。
        load("kb-product", "product-catalog-v2.md");
        load("kb-brand", "brand-tone.md");
        load("kb-compliance", "amazon-compliance.md");
        load("kb-sop", "metric-definitions.md");
    }

    /**
     * 灌入单篇演示文档：先按 {@code kbId} 判空，再读取 classpath 资源、切分并写入知识库。
     *
     * @param kbId     目标知识库标识（如 {@code kb-product}），同时用于判空与入库分区
     * @param fileName {@code classpath:seed/} 下的文件名，仅用于定位资源与日志
     */
    private void load(String kbId, String fileName) {
        try {
            // 幂等保护：按「这个具体文件是否已灌」判断，而不是「库里有没有文档」。
            // 这样即使库里已有旧版文档（如 product-catalog.md），新版 v2 仍能被灌入。
            boolean alreadyLoaded = documentRepository.findAllByKbId(kbId).stream()
                    .anyMatch(doc -> fileName.equals(doc.getFileName()));
            if (alreadyLoaded) {
                return;
            }
            ClassPathResource resource = new ClassPathResource("seed/" + fileName);
            String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int chunks = knowledgeBaseService.uploadText(kbId, fileName, text);
            log.info("演示知识文档已入库：{} -> {} ({} chunks)", kbId, fileName, chunks);
        } catch (Exception e) {
            // 只告警不抛出：种子数据失败不能阻断应用启动
            log.warn("演示知识文档灌入失败 {}：{}", fileName, e.getMessage());
        }
    }
}

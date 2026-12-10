package com.yue.ai.kb.config;

import com.yue.ai.kb.service.HashEmbeddingModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 向量模型选择：{@code auto} 模式探测本地 Ollama，在线用语义向量，离线自动降级到本地哈希向量。
 *
 * <h3>负责什么</h3>
 * <p>按 {@code app.rag.embedding-provider}（{@code auto} / {@code ollama} / {@code hash}）
 * 在启动期选定唯一的 {@link EmbeddingModel} Bean，打上 {@code @Primary}，
 * 供文档上传切分与相似度检索链路统一注入。</p>
 *
 * <h3>为什么这样设计</h3>
 * <p>语义向量（nomic-embed-text）召回质量高但依赖 Ollama 可用；哈希向量零依赖、离线可跑但没有语义能力。
 * 用「探测 + 降级」让演示环境无需任何外部依赖也能跑通 RAG 全链路，面试中也便于解释兜底策略。</p>
 *
 * <h3>关键约束</h3>
 * <ul>
 *   <li>一旦在进程内选定就不再切换：同一个 pgvector 向量库不能混用不同来源的向量，
 *       否则同一列里出现分布/维度不一致的向量会让相似度检索失真。</li>
 *   <li>当前 {@link HashEmbeddingModel} 与 nomic-embed-text 都是 {@code 768} 维，
 *       与 {@code spring.ai.vectorstore.pgvector.dimensions=768}、表 {@code knowledge_vectors} 严格一致；
 *       若改用 bge-m3（1024 维）必须同步改维度配置并重建表。</li>
 *   <li>显式指定 {@code ollama} 但探测/调用失败时直接抛异常，避免静默降级掩盖配置问题；
 *       只有 {@code auto} 才允许降级。</li>
 * </ul>
 */
@Slf4j
@Configuration
public class EmbeddingModelConfig {

    /**
     * 按配置策略选定并返回唯一的 RAG 向量模型 Bean。
     *
     * <p>顺序即优先级：显式 {@code hash} 优先 -> 取 Ollama Bean -> 真实调用探活 -> 按策略降级。
     * 先用 {@link ObjectProvider} 懒取，避免启动期强依赖 Ollama 自动配置；再发一条短文本探活，
     * 规避「Bean 存在但 Ollama 服务未就绪」的假可用。</p>
     *
     * @param ollamaProvider     Ollama 向量模型的懒加载提供者，不存在时返回 {@code null}
     * @param hashEmbeddingModel 本地哈希向量兜底实现（固定 768 维、L2 归一化）
     * @param provider          选择策略：{@code auto} / {@code ollama} / {@code hash}
     * @return 本进程内固定使用的 {@link EmbeddingModel}，后续不再切换
     * @throws IllegalStateException 显式要求 {@code ollama} 但 Bean 缺失或探活失败时
     */
    @Bean("ragEmbeddingModel")
    @Primary
    public EmbeddingModel ragEmbeddingModel(
            ObjectProvider<OllamaEmbeddingModel> ollamaProvider,
            HashEmbeddingModel hashEmbeddingModel,
            @Value("${app.rag.embedding-provider:auto}") String provider) {

        if ("hash".equalsIgnoreCase(provider)) {
            log.info("RAG 向量模型：本地哈希向量（离线可用，语义能力有限）");
            return hashEmbeddingModel;
        }

        OllamaEmbeddingModel ollama = ollamaProvider.getIfAvailable();
        if (ollama == null) {
            if ("ollama".equalsIgnoreCase(provider)) {
                throw new IllegalStateException("配置要求使用 Ollama 向量模型，但未找到 OllamaEmbeddingModel Bean");
            }
            log.info("RAG 向量模型：本地哈希向量（未检测到 Ollama 自动配置）");
            return hashEmbeddingModel;
        }

        try {
            // 真实调用一次比只判断 Bean 是否存在更可靠：服务没起来时 embed 会抛异常
            float[] probe = ollama.embed("knowledge hub 向量模型健康检查");
            if (probe != null && probe.length > 0) {
                log.info("RAG 向量模型：Ollama 语义向量，维度 {}", probe.length);
                return ollama;
            }
        } catch (Exception e) {
            log.warn("Ollama 向量模型不可用，自动降级到本地哈希向量：{}", e.getMessage());
        }
        if ("ollama".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("Ollama 向量模型不可用：" + eMessage(ollama));
        }
        return hashEmbeddingModel;
    }

    /**
     * 再次调用 Ollama 以提取更具体的异常信息，仅用于拼装报错文案，不参与模型选择。
     *
     * @param ollama 待诊断的 Ollama 向量模型
     * @return 异常摘要；若二次调用侥幸成功则返回「未知原因」
     */
    private String eMessage(OllamaEmbeddingModel ollama) {
        try {
            ollama.embed("probe");
            return "未知原因";
        } catch (Exception e) {
            return e.getMessage();
        }
    }
}

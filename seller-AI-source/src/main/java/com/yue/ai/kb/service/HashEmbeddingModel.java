package com.yue.ai.kb.service;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 零依赖的确定性本地向量模型（离线降级方案），用于没有 Ollama / 云 Embedding 时仍能跑通 RAG 全链路。
 *
 * <p><b>为什么需要它</b>：演示/联调环境常常既没有云 Key 也没启动 Ollama，
 * 若 Embedding 直接抛异常，切分、入库、检索整条链路都会断；本模型让「无 Key 无 Ollama」也能端到端跑通，
 * 且输出确定（同文本必得同向量），便于复现问题。</p>
 *
 * <p><b>算法</b>：中文按单字 + 二元字组切词，英文按单词切词，FNV-1a 哈希到固定维度并做 L2 归一化。</p>
 *
 * <p><b>关键约束</b>：{@link #DIMENSIONS} = 768 必须与 pgvector 表定义的向量维度一致，否则写入被拒；
 * 这是哈希投影而非语义向量，语义能力有限（同义、上下位关系都无法表达），
 * <b>生产环境必须换成 bge-m3 / nomic-embed-text 等语义向量模型</b>（见 application.yml
 * 的 app.rag.embedding-provider）。</p>
 */
@Component("hashEmbeddingModel")
public class HashEmbeddingModel implements EmbeddingModel {

    private static final int DIMENSIONS = 768;
    private static final int FNV_PRIME = 0x01000193;
    private static final int FNV_OFFSET = 0x811c9dc5;

    /**
     * 批量嵌入：对每条 instruction 生成向量，并按原顺序带回 index。
     *
     * @param request 嵌入请求；getInstructions() 为 null 时按空列表处理
     * @return 与输入一一对应的 Embedding 列表
     */
    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> texts = request.getInstructions() == null ? List.of() : request.getInstructions();
        List<Embedding> results = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            results.add(new Embedding(embed(texts.get(i)), i));
        }
        return new EmbeddingResponse(results);
    }

    /**
     * EmbeddingModel 接口方法：直接对文档正文做嵌入。
     *
     * @param document 待嵌入文档
     * @return 768 维 L2 归一化向量
     */
    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    /**
     * @return 向量维度 768，必须与 pgvector 表的 vector(768) 定义一致；改这里要同步改表结构
     */
    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    /**
     * 核心哈希嵌入算法：
     * <ol>
     *   <li>统一小写 + 压缩空白（Locale.ROOT 避免区域大小写折叠差异）；</li>
     *   <li>逐字符：字母/数字取单字（权重 1.0）与相邻二元组（权重 0.55）；</li>
     *   <li>正则切词：长度 &gt; 1 且不含中文的英文整词取权重 1.2；</li>
     *   <li>所有 token 经 FNV-1a 投到 768 维后做 L2 归一化。</li>
     * </ol>
     *
     * <p>权重差异的用意：整词 &gt; 单字 &gt; 二元组——英文靠整词保证精确匹配，中文靠二元组提供模糊召回。</p>
     *
     * @param text 原始文本，null/空白返回零向量
     * @return 768 维单位向量（零文本返回零向量）
     */
    public float[] embed(String text) {
        float[] vector = new float[DIMENSIONS];
        if (text == null || text.isBlank()) {
            // 零文本返回零向量：pgvector 可接受，且与任何向量的余弦相似度都是 0
            return vector;
        }
        // Locale.ROOT 避免土耳其语等区域的大小写折叠差异，确保同文本必得同向量
        String normalized = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                addToken(vector, String.valueOf(c), 1.0f);
                if (i + 1 < normalized.length()) {
                    char next = normalized.charAt(i + 1);
                    if (Character.isLetterOrDigit(next)) {
                        // 二元字组权重低于单字：提供模糊匹配，但不过度主导向量方向
                        addToken(vector, String.valueOf(c) + next, 0.55f);
                    }
                }
            }
        }
        for (String word : normalized.split("[^a-z0-9\\u4e00-\\u9fa5]+")) {
            // 中文已被单字/二元组覆盖，这里只补英文整词，避免重复计权
            if (word.length() > 1 && !containsChinese(word)) {
                // 整词权重最高：英文整词命中比字符 n-gram 更精确
                addToken(vector, word, 1.2f);
            }
        }
        return normalize(vector);
    }

    /**
     * @return 是否含 CJK 基本区汉字（\u4e00-\u9fa5）；用于避免中文被当成英文整词重复计权
     */
    private boolean containsChinese(String s) {
        for (char c : s.toCharArray()) {
            if (c >= '\u4e00' && c <= '\u9fa5') {
                return true;
            }
        }
        return false;
    }

    /**
     * 把一个 token 的哈希值带符号地加权累加到对应维度。
     *
     * <p>符号位技巧：用 hash 的第 16 位决定 +1/-1，使不同 token 发生哈希碰撞时正负可相互抵消，
     * 降低同向叠加误差；floorMod 保证负哈希值也能映射到合法下标。</p>
     *
     * @param vector 目标向量（原地累加）
     * @param token  切出的字/词
     * @param weight 该 token 的权重
     */
    private void addToken(float[] vector, String token, float weight) {
        int hash = fnv1a(token);
        int index = Math.floorMod(hash, DIMENSIONS);
        float sign = ((hash >>> 16) & 1) == 0 ? 1.0f : -1.0f;
        vector[index] += sign * weight;
    }

    /**
     * FNV-1a 32 位哈希（使用标准 offset basis 与 prime 常量）。
     *
     * <p>按 UTF-8 字节而非 char 计算，让中文多字节字符也参与哈希；{@code b & 0xff} 是必要的，
     * 因为 Java byte 有符号，不掩码会污染高位。选 FNV-1a 是因为实现极简、无依赖、分布均匀，
     * 足以做确定性投影（非加密用途，抗碰撞不是目标）。</p>
     *
     * @param value 输入 token
     * @return 32 位哈希值（可能为负）
     */
    private int fnv1a(String value) {
        int hash = FNV_OFFSET;
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            hash ^= (b & 0xff);
            hash *= FNV_PRIME;
        }
        return hash;
    }

    /**
     * L2 归一化，使向量落在单位球面上。
     *
     * <p>pgvector 的 cosine 距离对模长不敏感，但归一化后可直接用内积当余弦相似度，
     * 也便于和语义模型产出的向量保持同一口径；零向量跳过除法以避免 NaN。</p>
     *
     * @param vector 待归一化向量（原地修改）
     * @return 原向量引用（已归一化，或仍为零向量）
     */
    private float[] normalize(float[] vector) {
        double sum = 0.0;
        for (float v : vector) {
            sum += v * v;
        }
        double norm = Math.sqrt(sum);
        if (norm > 0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) (vector[i] / norm);
            }
        }
        return vector;
    }
}

package com.yue.ai.kb.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 知识库元信息实体，对应表 {@code kb_info}。
 *
 * <p>负责什么：描述一个知识库的业务定位（type）、基本信息，以及冗余维护的
 * 文档数与向量块数，让列表页可以直接展示统计值而不必每次 COUNT 子表。
 *
 * <p>四类知识库的业务含义：
 * <ul>
 *   <li>{@code PRODUCT} 商品知识：类目、属性、卖点等客观商品事实；</li>
 *   <li>{@code BRAND_SCRIPT} 品牌话术：品牌调性与 Listing 文案口径，供文案生成 Agent 检索；</li>
 *   <li>{@code COMPLIANCE} 合规规则：平台禁词、绝对化用语等约束，生成文案后必须校验；</li>
 *   <li>{@code SOP} 运营流程：补货、备货、投放等标准操作规范。</li>
 * </ul>
 * type 用字符串而非 enum，是为了新增知识库类型时不必改动实体代码与数据库约束；
 * 取值约定由本注释和调用方共同维护。
 */
@Entity
@Table(name = "kb_info")
public class KnowledgeBaseEntity {

    /** 业务 id（UUID），由应用生成，便于在向量 metadata 与 URL 中直接引用。 */
    @Id
    private String id;

    /** 知识库名称，列表页与检索引用中展示。 */
    @Column(nullable = false)
    private String name;

    /** 用途摘要；限制 500 字符，足够说明定位又不会让列表查询搬运大段文本。 */
    @Column(length = 500)
    private String description;

    /** PRODUCT / BRAND_SCRIPT / COMPLIANCE / SOP：分别承载商品事实、品牌话术、合规规则与运营 SOP。 */
    @Column(nullable = false)
    private String type;

    /** 文档数：已上传的文件条数（等于 kb_document 行数），不是向量块数。 */
    private Integer docCount = 0;

    /** 向量块数：切分后写入向量库的块总数；一份文档通常对应多块，一般大于 docCount。 */
    private Integer vectorCount = 0;

    /** 创建时间，仅在构造时赋值，之后不可变。 */
    private LocalDateTime createdAt;

    /** 最后更新时间，由 {@link #touch()} 在每次更新时自动刷新。 */
    private LocalDateTime updatedAt;

    /** JPA 要求的无参构造器，仅供框架反射使用。 */
    public KnowledgeBaseEntity() {
    }

    /**
     * 新建知识库：同时初始化创建时间和更新时间，避免 updatedAt 初始为 null。
     *
     * @param id 业务 id
     * @param name 知识库名称
     * @param description 用途摘要
     * @param type 库类型（PRODUCT / BRAND_SCRIPT / COMPLIANCE / SOP）
     */
    public KnowledgeBaseEntity(String id, String name, String description, String type) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.type = type;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * JPA 更新回调：任何更新都自动刷新 updatedAt。
     *
     * <p>为什么放在实体里：docCount / vectorCount 会在文档上传、删除等多处被修改，
     * 若由每个调用方手动写时间戳极易遗漏；回调保证"只要发生更新，时间就是新的"。
     * createdAt 不参与其中，因此创建时间不可变。
     */
    @PreUpdate
    public void touch() {
        this.updatedAt = LocalDateTime.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public Integer getDocCount() { return docCount; }
    public void setDocCount(Integer docCount) { this.docCount = docCount; }
    public Integer getVectorCount() { return vectorCount; }
    public void setVectorCount(Integer vectorCount) { this.vectorCount = vectorCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}

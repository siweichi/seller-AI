package com.yue.ai.kb.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 知识库中一份已上传文档的元数据记录，对应表 {@code kb_document}。
 *
 * <p>负责什么：记录"哪个知识库里有哪个文件、切成了多少块、文件落在哪里"，
 * 并通过 docId 与向量库中的切分块关联。
 *
 * <p>为什么这样设计：主键采用业务生成的稳定 docId（UUID）而不是数据库自增 ID，
 * 因为每一条向量切分块都要把 docId 写进 metadata。文档更新时可以先按 docId
 * 删除旧向量和旧记录，再写入新版本，从而避免新旧版本共存导致同一问题检索出重复
 * 甚至互相矛盾的片段；自增主键在写向量前无法确定，不适合这种"先删后加"的更新方式。
 */
@Entity
@Table(name = "kb_document")
public class DocumentEntity {

    /** 稳定文档标识（UUID），由应用生成并写入向量 metadata，是更新/删除的定位键。 */
    @Id
    private String id;

    /** 所属知识库 id（逻辑外键），向量检索时按它过滤，避免跨库命中。 */
    @Column(nullable = false)
    private String kbId;

    /** 原始文件名，用于列表展示与引用溯源。 */
    @Column(nullable = false)
    private String fileName;

    /** 文件实际存储路径；文本直灌场景保存 {@code inline://} 伪协议地址。 */
    private String filePath;

    /** 文档切分后的向量块数；默认 0 避免新建实体出现 null，便于直接累加统计。 */
    private Integer chunkCount = 0;

    /** 上传时间，在构造新记录时赋值，与向量写入保持同一时刻。 */
    private LocalDateTime uploadTime;

    /** JPA 要求的无参构造器，仅供框架反射使用。 */
    public DocumentEntity() {
    }

    /**
     * 新建文档记录：传入预先生成的稳定 docId 与文件信息，同时记录上传时间。
     *
     * <p>上传时间不用 {@code @PrePersist}，是因为记录总是在入库前随向量一起构造，
     * 构造即赋值可避免落库回调与向量写入之间的时间差。
     *
     * @param id 预先生成的稳定 docId
     * @param kbId 所属知识库 id
     * @param fileName 原始文件名
     * @param filePath 存储路径，文本直灌时为 {@code inline://} 伪协议
     */
    public DocumentEntity(String id, String kbId, String fileName, String filePath) {
        this.id = id;
        this.kbId = kbId;
        this.fileName = fileName;
        this.filePath = filePath;
        this.uploadTime = LocalDateTime.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getKbId() { return kbId; }
    public void setKbId(String kbId) { this.kbId = kbId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public Integer getChunkCount() { return chunkCount; }
    public void setChunkCount(Integer chunkCount) { this.chunkCount = chunkCount; }
    public LocalDateTime getUploadTime() { return uploadTime; }
    public void setUploadTime(LocalDateTime uploadTime) { this.uploadTime = uploadTime; }
}

package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.DocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 文档元数据的 JPA 仓储，主键是应用预先生成的 docId（{@link String}）。
 *
 * <p>额外提供按知识库查询与计数的方法，供知识库删除、文档统计等场景使用；
 * 其余 CRUD 由 {@link JpaRepository} 提供。
 */
public interface DocumentRepository extends JpaRepository<DocumentEntity, String> {
    /**
     * 查询指定知识库下的全部文档记录。
     *
     * <p>典型用途：删除知识库时先查出文档，再级联清理向量与记录。
     *
     * @param kbId 知识库 id
     * @return 该知识库的文档列表，无文档时为空列表
     */
    List<DocumentEntity> findAllByKbId(String kbId);

    /**
     * 统计指定知识库的文档条数（文件数，不是向量块数）。
     *
     * @param kbId 知识库 id
     * @return 文档数量，由 Spring Data 派生 COUNT 查询
     */
    long countByKbId(String kbId);
}

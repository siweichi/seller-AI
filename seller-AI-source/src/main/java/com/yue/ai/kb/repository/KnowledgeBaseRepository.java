package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.KnowledgeBaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 知识库元信息的 JPA 仓储，主键是业务 id（{@link String}）。
 *
 * <p>只补充"按创建时间倒序列出"这一页面查询，其余 CRUD 由 {@link JpaRepository} 提供。
 */
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBaseEntity, String> {
    /**
     * 按创建时间倒序列出全部知识库，最新创建的排在最前。
     *
     * <p>用途：知识库管理页默认展示最近新建的库；排序下推到数据库执行，
     * 避免在内存中排序带来的额外开销。
     *
     * @return 全部知识库，无数据时为空列表
     */
    List<KnowledgeBaseEntity> findAllByOrderByCreatedAtDesc();
}

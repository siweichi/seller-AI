package com.yue.ai.kb.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * pgvector 基础设施保障：{@code PgVectorStore} 完全由 Spring AI starter 依据
 * {@code spring.ai.vectorstore.pgvector.*} 自动配置，本类不重复声明任何向量库 Bean。
 *
 * <h3>负责什么</h3>
 * <p>只通过 {@link InitializingBean} 在启动期执行 {@code CREATE EXTENSION IF NOT EXISTS vector}，
 * 保证数据库具备 pgvector 扩展；建表与索引由 {@code initialize-schema=true} 交给 PgVectorStore 自动完成。</p>
 *
 * <h3>关键约束 / 业务背景</h3>
 * <ul>
 *   <li>表 {@code knowledge_vectors} 固定使用 {@code HNSW} 索引 + {@code cosine_distance} + {@code 768} 维，
 *       与向量模型输出维度严格绑定（见 {@link EmbeddingModelConfig}）。</li>
 *   <li>为什么把建扩展放在这里而不是交给 starter：扩展创建通常需要较高数据库权限，
 *       且必须先于建表；用 {@link InitializingBean} 让执行时机明确、日志可观测。</li>
 *   <li>为什么返回 {@link InitializingBean} 而不是用 {@code @PostConstruct}：把初始化纳入 Spring 生命周期，
 *       {@link JdbcTemplate} 由容器注入，集成测试中可方便地替换数据源。</li>
 * </ul>
 */
@Slf4j
@Configuration
public class VectorStoreConfig {

    /**
     * 在容器刷新阶段确保 pgvector 扩展存在（幂等，重复启动安全）。
     *
     * @param jdbcTemplate 由自动配置提供的数据源访问模板
     * @return 初始化钩子；Spring 会在 Bean 属性设置完成后调用其 {@code afterPropertiesSet}
     */
    @Bean
    public InitializingBean pgVectorExtensionInitializer(JdbcTemplate jdbcTemplate) {
        return () -> {
            // IF NOT EXISTS 保证幂等：容器重建或应用重启时重复执行不会报错
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
            log.info("PostgreSQL pgvector 扩展已就绪");
        };
    }
}

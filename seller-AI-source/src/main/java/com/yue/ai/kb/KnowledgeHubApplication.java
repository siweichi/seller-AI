package com.yue.ai.kb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 电商运营 AI Agent 知识库平台的 Spring Boot 应用入口。
 *
 * <h3>负责什么</h3>
 * <p>作为整个后端（多模型接入、RAG 知识库、Redis 多轮记忆、七个业务 Agent）的统一装配入口，
 * 由 {@link SpringBootApplication} 承担组件扫描、自动配置与配置属性绑定。</p>
 *
 * <h3>为什么这样设计</h3>
 * <p>{@code @SpringBootApplication} 组合了配置类、自动配置与组件扫描，使 {@code com.yue.ai.kb}
 * 包下的 Controller / Service / Repository / Agent 自动注册；平台虽然拆成四层，但进程只需要一个入口，
 * 把横切开关收敛在主类上，避免散落到各业务配置里难以追踪。</p>
 *
 * <h3>关键约束 / 业务背景</h3>
 * <p>{@code @EnableAsync} 当前业务尚未大量使用，是为后续异步报表导出、批量向量化/文档入库等
 * 耗时任务预留线程池能力（线程池由 Spring Boot 自动配置提供）。注意：异步线程不会自动继承
 * {@code ThreadLocal} 上下文（如 {@code conversationId}、租户信息），需要显式传递或装饰器透传。</p>
 */
@SpringBootApplication
@EnableAsync
public class KnowledgeHubApplication {

    /**
     * 启动应用：加载配置、初始化 Bean（含向量库与模型客户端）并启动内嵌 Web 容器。
     *
     * <p>{@link SpringApplication#run(Class, String...)} 会按序完成环境准备、上下文刷新与
     * {@code ApplicationReadyEvent} 发布，种子数据的灌入正是监听该就绪事件后才触发（见 SeedDataLoader）。</p>
     *
     * @param args 命令行参数，可用于覆盖配置文件中的属性（如 {@code --server.port=8081}）
     */
    public static void main(String[] args) {
        SpringApplication.run(KnowledgeHubApplication.class, args);
    }
}

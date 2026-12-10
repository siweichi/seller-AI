package com.yue.ai.kb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 电商运营 AI Agent 知识库平台的 Spring Boot 应用入口>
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

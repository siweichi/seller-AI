package com.yue.ai.kb.domain;

import java.util.List;
import java.util.Map;

/** Agent 与知识库接口使用的 DTO 集合。 */
public final class AgentDtos {

    private AgentDtos() {}

    /** Agent 展示信息。 */
    public record AgentInfo(
            String id,
            String name,
            String category,
            String description,
            String example,
            String recommendedModel
    ) {}

    /**
     * Agent 运行请求。
     *
     * <p>无会话字段：Listing 文案是一次性生成任务，不做多轮对话，每次请求彼此独立。
     * 历史上这里曾有 conversationId + Redis 多轮记忆，但在非对话框场景下只会导致
     * 模型复述上次生成的结果（"每次生成都一样"），已移除。</p>
     */
    public record AgentRunRequest(
            String agentId,
            String input,
            String model,
            Map<String, Object> params
    ) {}

    /** Agent 运行响应。 */
    public record AgentRunResponse(
            String agentId,
            String agentName,
            String input,
            String output,
            String model,
            long latencyMs,
            List<String> toolsUsed
    ) {}

    /** 新建知识库请求，内部 RAG 维护使用。 */
    public record KnowledgeBaseRequest(
            String name,
            String description,
            String type
    ) {}

    /** 知识库检索请求。 */
    public record SearchRequest(
            String query,
            String kbId,
            Integer topK
    ) {}

    /** 知识库检索命中结果。 */
    public record SearchResult(
            String document,
            String content,
            double score
    ) {}
}

package com.yue.ai.kb.agent;

import com.yue.ai.kb.domain.AgentDtos.AgentInfo;
import com.yue.ai.kb.domain.AgentDtos.AgentRunRequest;
import com.yue.ai.kb.domain.AgentDtos.AgentRunResponse;
import com.yue.ai.kb.service.KnowledgeBaseService;
import com.yue.ai.kb.service.ModelRouterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Agent 编排器：把注册表中的定义拼装成一次可执行的模型调用。
 *
 * <p>当前只服务 Listing 文案助手，保留模型路由、工具注入、RAG 三层结构，
 * 后续扩展其他 Agent 不需要重写调用链。每次调用彼此独立，无会话记忆。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentOrchestrator {

    private final AgentRegistry registry;
    private final ModelRouterService router;
    private final ListingTools tools;
    private final KnowledgeBaseService knowledgeBaseService;

    private final AtomicLong runCount = new AtomicLong();

    /** 返回前端可展示的 Agent 元信息。 */
    public List<AgentInfo> listAgents() {
        return registry.all().stream().map(AgentRegistry.AgentDefinition::info).toList();
    }

    /** 同步执行 Agent，返回完整结果。 */
    public AgentRunResponse run(AgentRunRequest request) {
        AgentRegistry.AgentDefinition definition = registry.get(request.agentId());
        long start = System.currentTimeMillis();
        String requestedModel = request.model() == null
                ? definition.info().recommendedModel() : request.model();
        String model = router.resolve(requestedModel);
        int inputLen = request.input() == null ? 0 : request.input().length();
        log.info("[MODEL-CALL-START] agent={} requestedModel={} actualModel={} kbId={} inputLen={}",
                request.agentId(), requestedModel, model,
                request.params() == null ? null : request.params().get("kbId"), inputLen);
        try {
            String output = buildSpec(request, definition, model).call().content();
            long cost = System.currentTimeMillis() - start;
            int outputLen = output == null ? 0 : output.length();
            log.info("[MODEL-CALL-DONE] agent={} model={} outputLen={} costMs={} success=true",
                    request.agentId(), model, outputLen, cost);
            runCount.incrementAndGet();
            return new AgentRunResponse(
                    definition.info().id(),
                    definition.info().name(),
                    request.input(),
                    output == null ? "" : output,
                    model,
                    cost,
                    definition.toolNames()
            );
        } catch (Exception e) {
            log.error("[MODEL-CALL-ERROR] agent={} model={} costMs={} error={}",
                    request.agentId(), model, System.currentTimeMillis() - start, e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 流式执行 Agent：以 SSE 片段推送生成内容。
     *
     * <p>前端用 fetch + ReadableStream 解析 data: 行，因此这里直接返回文本片段流。</p>
     */
    public Flux<String> stream(AgentRunRequest request) {
        AgentRegistry.AgentDefinition definition = registry.get(request.agentId());
        String requestedModel = request.model() == null
                ? definition.info().recommendedModel() : request.model();
        String model = router.resolve(requestedModel);
        long start = System.currentTimeMillis();
        java.util.concurrent.atomic.AtomicInteger chunkCount = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger outputLen = new java.util.concurrent.atomic.AtomicInteger();
        log.info("[MODEL-STREAM-START] agent={} requestedModel={} actualModel={} kbId={} inputLen={}",
                request.agentId(), requestedModel, model,
                request.params() == null ? null : request.params().get("kbId"),
                request.input() == null ? 0 : request.input().length());
        return buildSpec(request, definition, model).stream().content()
                .doOnNext(chunk -> {
                    chunkCount.incrementAndGet();
                    outputLen.addAndGet(chunk == null ? 0 : chunk.length());
                })
                .doOnComplete(() -> {
                    long cost = System.currentTimeMillis() - start;
                    log.info("[MODEL-STREAM-DONE] agent={} model={} chunks={} outputLen={} costMs={} success=true",
                            request.agentId(), model, chunkCount.get(), outputLen.get(), cost);
                    runCount.incrementAndGet();
                })
                .doOnError(e -> log.error("[MODEL-STREAM-ERROR] agent={} model={} chunks={} costMs={} error={}",
                        request.agentId(), model, chunkCount.get(),
                        System.currentTimeMillis() - start, e.getMessage(), e))
                .onErrorResume(e -> Flux.just("\n\n[模型调用失败：" + e.getMessage() + "]"));
    }

    /** 进程内成功调用次数，重启归零。 */
    public long runCount() {
        return runCount.get();
    }

    /**
     * 组装 ChatClient 请求：System Prompt → 工具 → RAG。
     *
     * <p>无会话记忆：Listing 是一次性生成任务，每次请求彼此独立。
     * RAG Advisor 最后挂载，把检索到的知识库文档作为补充参考注入。</p>
     */
    private ChatClient.ChatClientRequestSpec buildSpec(
            AgentRunRequest request,
            AgentRegistry.AgentDefinition definition,
            String model) {

        ChatClient.ChatClientRequestSpec spec = router.get(model).prompt()
                .system(definition.systemPrompt())
                .user(request.input())
                .tools(tools);

        if (definition.useKnowledgeBase()) {
            String kbId = request.params() == null ? null : String.valueOf(request.params().get("kbId"));
            // 用 Listing 专用 RAG 模板：知识库作为补充参考，禁止因资料不全而拒答
            spec = spec.advisors(knowledgeBaseService.listingAdvisor(
                    kbId == null || kbId.equals("null") || kbId.isBlank() ? null : kbId));
        }
        return spec;
    }
}

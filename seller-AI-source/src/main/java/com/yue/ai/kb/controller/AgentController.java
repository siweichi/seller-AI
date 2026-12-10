package com.yue.ai.kb.controller;

import com.yue.ai.kb.agent.AgentOrchestrator;
import com.yue.ai.kb.domain.AgentDtos.AgentInfo;
import com.yue.ai.kb.domain.AgentDtos.AgentRunRequest;
import com.yue.ai.kb.domain.AgentDtos.AgentRunResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * Listing 文案助手 API：列出 Agent、同步运行、流式运行和调用统计。
 */
@RestController
@RequestMapping("/api/agents")
@RequiredArgsConstructor
public class AgentController {

    private final AgentOrchestrator orchestrator;

    /** Agent 清单，当前只有 listing-copy。 */
    @GetMapping
    public List<AgentInfo> list() {
        return orchestrator.listAgents();
    }

    /** 同步运行 Listing 文案助手。 */
    @PostMapping("/run")
    public AgentRunResponse run(@RequestBody AgentRunRequest request) {
        return orchestrator.run(request);
    }

    /** SSE 流式运行 Listing 文案助手。 */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestBody AgentRunRequest request) {
        return orchestrator.stream(request);
    }

    /** 演示用调用统计。 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return Map.of("totalRuns", orchestrator.runCount());
    }
}

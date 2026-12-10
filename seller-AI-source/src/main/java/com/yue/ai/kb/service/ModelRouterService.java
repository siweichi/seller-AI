package com.yue.ai.kb.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 模型路由：把请求的模型 key 解析为实际可用的 ChatClient。
 *
 * <p>降级链：deepseek → qwen → ollama → demo。demo 只用于跑通链路，不产出业务结论。</p>
 */
@Slf4j
@Service
public class ModelRouterService {

    private final Map<String, ChatClient> clients;
    private final String deepseekKey;
    private final String qwenKey;
    private final String ollamaBaseUrl;

    private volatile long lastProbe = 0L;
    private volatile boolean ollamaUp = false;

    public ModelRouterService(
            @Qualifier("modelChatClients") Map<String, ChatClient> clients,
            @Value("${app.models.deepseek.api-key:}") String deepseekKey,
            @Value("${app.models.qwen.api-key:}") String qwenKey,
            @Value("${spring.ai.ollama.base-url}") String ollamaBaseUrl) {
        this.clients = clients;
        this.deepseekKey = deepseekKey;
        this.qwenKey = qwenKey;
        this.ollamaBaseUrl = ollamaBaseUrl;
    }

    /** 解析实际可用的模型 key。 */
    public String resolve(String requested) {
        boolean hasDeepseek = deepseekKey != null && !deepseekKey.isBlank();
        boolean hasQwen = qwenKey != null && !qwenKey.isBlank();
        if (requested == null || requested.isBlank() || !clients.containsKey(requested)) {
            return hasDeepseek ? "deepseek" : (hasQwen ? "qwen" : "demo");
        }
        if ("demo".equals(requested)) return "demo";
        if ("deepseek".equals(requested) && !hasDeepseek) {
            return hasQwen ? "qwen" : (probeOllama() ? "ollama" : "demo");
        }
        if ("qwen".equals(requested) && !hasQwen) {
            return hasDeepseek ? "deepseek" : (probeOllama() ? "ollama" : "demo");
        }
        if ("ollama".equals(requested) && !probeOllama()) {
            return hasDeepseek ? "deepseek" : (hasQwen ? "qwen" : "demo");
        }
        return requested;
    }

    /** 取已降级后的 ChatClient。 */
    public ChatClient get(String modelKey) {
        return clients.get(resolve(modelKey));
    }

    /** 探测 Ollama，结果缓存 30 秒。 */
    private boolean probeOllama() {
        long now = System.currentTimeMillis();
        if (now - lastProbe < 30_000) return ollamaUp;
        lastProbe = now;
        try {
            RestClient client = RestClient.builder().baseUrl(ollamaBaseUrl).build();
            String body = client.get().uri("/api/tags").retrieve().body(String.class);
            ollamaUp = body != null && body.contains("models");
        } catch (Exception e) {
            ollamaUp = false;
            log.debug("Ollama 探测失败：{}", e.getMessage());
        }
        return ollamaUp;
    }
}

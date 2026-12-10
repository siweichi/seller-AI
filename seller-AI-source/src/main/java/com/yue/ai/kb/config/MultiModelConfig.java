package com.yue.ai.kb.config;

import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 多模型接入：对外统一暴露 {@link ChatClient} API，底层可运行时切换四个实现
 * （DeepSeek、通义千问、本地 Ollama、无 Key 演示模型）。
 *
 * <h3>负责什么</h3>
 * <p>构造四个带业务语义名称的 {@link ChatModel} Bean，并汇总为一个以模型名为 key 的
 * {@code Map<String, ChatClient>}；业务侧（ModelRouterService）只按 key 取用，不感知具体实现类。</p>
 *
 * <h3>为什么这样设计</h3>
 * <p>DeepSeek 与通义千问都兼容 OpenAI 协议，但 {@code base-url} 与 {@code model} 不同；
 * Spring AI 的自动配置只能绑定一套 {@code spring.ai.openai.*}，无法同时支撑两家云厂商，
 * 因此这里显式为每家各构造一个独立的 {@link OpenAIClient}，而不是复用自动配置的单例 Bean。
 * 同时保留 Ollama 走本地 HTTP 接口、演示模型走纯 Java 兜底，形成「在线云模型优先、本地可离线兜底」的梯度。</p>
 *
 * <h3>关键约束 / 踩过的坑（Spring AI 2.0.3）</h3>
 * <ul>
 *   <li>OpenAI 兼容模型必须显式构造 {@link OpenAIClientImpl}：{@code ClientOptions} 中必须同时提供
 *       {@code httpClient}（这里用 {@link SpringAiOpenAiHttpClient}，与 Spring AI 的请求/响应抽象对齐）
 *       和 credential（即 {@code apiKey}）；缺少任一都会在调用期报错。</li>
 *   <li>{@code OpenAiChatModel.builder()} 必须同时设置 {@code openAiClient} 与
 *       {@code openAiClientAsync}（取 {@code client.async()}）；否则 2.0.3 的 {@code build()}
 *       会因缺少异步 credential 报「credential 缺失」错误——这是 1.x 升级到 2.0.3 的高频坑。</li>
 *   <li>2.0.3 的 Ollama builder 是 {@code options(...)} 且类型必须是 {@link OllamaChatOptions}；
 *       1.x 的 {@code defaultOptions(...)} / {@code OllamaOptions} 已失效，照抄旧版示例会编译不过。</li>
 *   <li>{@code modelChatClients} 的 key 是运行时路由键，必须与前端 / 接口传入的 {@code model} 值一致
 *       （{@code deepseek} / {@code qwen} / {@code ollama} / {@code demo}），改名会直接导致路由找不到模型。</li>
 * </ul>
 */
@Configuration
public class MultiModelConfig {

    /**
     * 文案生成温度：越高每次输出差异越大。
     * 从配置注入（默认 0.85），便于在不改代码的情况下调节生成多样性。
     */
    private static final String DEFAULT_TEMPERATURE = "${app.models.temperature:0.85}";

    /**
     * 构造 DeepSeek 的 ChatModel Bean；DeepSeek 走 OpenAI 兼容协议，复用专属客户端构造逻辑。
     *
     * <p>设计意图：{@code sk-placeholder} 只在未配置真实 Key 时让 Bean 能顺利创建；
     * 真正的可用性由 ModelRouterService 结合健康检查决定，未配置 Key 时自动路由到 demo 模型。
     * {@code temperature=0.6} 在运营文案的确定性与创造性之间折中。</p>
     *
     * @param apiKey    DeepSeek API Key，来自 {@code app.models.deepseek.api-key}，可为空
     * @param baseUrl   DeepSeek 兼容接口地址，来自 {@code app.models.deepseek.base-url}
     * @param chatModel 模型名（如 {@code deepseek-chat}），来自 {@code app.models.deepseek.chat-model}
     * @return 绑定到 DeepSeek 端点与模型名的 {@link ChatModel}
     */
    @Bean("deepseekChatModel")
    public ChatModel deepseekChatModel(
            @Value("${app.models.deepseek.api-key:}") String apiKey,
            @Value("${app.models.deepseek.base-url}") String baseUrl,
            @Value("${app.models.deepseek.chat-model}") String chatModel,
            @Value(DEFAULT_TEMPERATURE) double temperature) {
        OpenAIClient client = openAiClient(apiKey, baseUrl);
        return OpenAiChatModel.builder()
                .openAiClient(client)
                .openAiClientAsync(client.async())
                .options(OpenAiChatOptions.builder()
                        .apiKey((apiKey == null || apiKey.isBlank()) ? "sk-placeholder" : apiKey)
                        .baseUrl(baseUrl)
                        .model(chatModel)
                        .temperature(temperature)
                        .build())
                .build();
    }

    /**
     * 构造通义千问（DashScope OpenAI 兼容模式）的 ChatModel Bean。
     *
     * <p>与 DeepSeek 的差别只在 {@code base-url} 与 {@code model}，因此两者各持一个
     * {@link OpenAIClient} 实例，避免共享客户端导致请求打到错误端点。</p>
     *
     * @param apiKey    DashScope API Key，来自 {@code app.models.qwen.api-key}，可为空
     * @param baseUrl   兼容模式端点，来自 {@code app.models.qwen.base-url}
     * @param chatModel 模型名（如 {@code qwen-plus}），来自 {@code app.models.qwen.chat-model}
     * @return 绑定到通义千问端点与模型名的 {@link ChatModel}
     */
    @Bean("qwenChatModel")
    public ChatModel qwenChatModel(
            @Value("${app.models.qwen.api-key:}") String apiKey,
            @Value("${app.models.qwen.base-url}") String baseUrl,
            @Value("${app.models.qwen.chat-model}") String chatModel,
            @Value(DEFAULT_TEMPERATURE) double temperature) {
        OpenAIClient client = openAiClient(apiKey, baseUrl);
        return OpenAiChatModel.builder()
                .openAiClient(client)
                .openAiClientAsync(client.async())
                .options(OpenAiChatOptions.builder()
                        .apiKey((apiKey == null || apiKey.isBlank()) ? "sk-placeholder" : apiKey)
                        .baseUrl(baseUrl)
                        .model(chatModel)
                        .temperature(temperature)
                        .build())
                .build();
    }

    /**
     * 构造本地 Ollama 的 ChatModel Bean，用于敏感数据不出网或离线演示。
     *
     * <p>2.0.3 兼容要点：必须用 {@code options(...)} + {@link OllamaChatOptions}，
     * 不再是 1.x 的 {@code defaultOptions(...)} / {@code OllamaOptions}。</p>
     *
     * @param baseUrl   Ollama 服务地址，来自 {@code spring.ai.ollama.base-url}
     * @param chatModel 本地模型名（如 {@code qwen2.5:7b}）
     * @return 绑定到本地 Ollama 端点的 {@link ChatModel}
     */
    @Bean("localOllamaChatModel")
    public ChatModel localOllamaChatModel(
            @Value("${spring.ai.ollama.base-url}") String baseUrl,
            @Value("${spring.ai.ollama.chat.options.model}") String chatModel,
            @Value(DEFAULT_TEMPERATURE) double temperature) {
        return OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl(baseUrl).build())
                .options(OllamaChatOptions.builder()
                        .model(chatModel)
                        .temperature(temperature)
                        .build())
                .build();
    }

    /**
     * 汇总所有模型为「路由键 -> ChatClient」映射，业务代码只依赖 key。
     *
     * <p>为什么用 {@link LinkedHashMap}：保持插入顺序，使模型列表接口返回稳定顺序，
     * 前端展示与默认选中行为可预测。</p>
     *
     * @param deepseekChatModel    DeepSeek 模型实现
     * @param qwenChatModel        通义千问模型实现
     * @param localOllamaChatModel 本地 Ollama 模型实现
     * @param localDemoChatModel   无 Key 演示模型实现（兜底，只回显链路状态，不生成业务结论）
     * @return key 为运行时路由键的 ChatClient 映射；key 变更会导致前端 model 参数失配
     */
    @Bean("modelChatClients")
    public Map<String, ChatClient> modelChatClients(
            ChatModel deepseekChatModel,
            ChatModel qwenChatModel,
            ChatModel localOllamaChatModel,
            ChatModel localDemoChatModel) {
        Map<String, ChatClient> clients = new LinkedHashMap<>();
        clients.put("deepseek", ChatClient.create(deepseekChatModel));
        clients.put("qwen", ChatClient.create(qwenChatModel));
        clients.put("ollama", ChatClient.create(localOllamaChatModel));
        clients.put("demo", ChatClient.create(localDemoChatModel));
        return clients;
    }

    /**
     * 显式构造 OpenAI 兼容客户端，供 DeepSeek / 通义千问复用构造逻辑但各自持有实例。
     *
     * <p>为什么不用自动配置：{@code spring.ai.openai.*} 只能表达一套端点，
     * 而本项目需要同时对接两家 {@code base-url} 不同的厂商。</p>
     *
     * <p>关键约束：{@code ClientOptions} 必须同时提供 {@code httpClient} 与 credential（{@code apiKey}）；
     * {@code httpClient} 使用 {@link SpringAiOpenAiHttpClient} 以复用 Spring AI 的 HTTP 抽象；
     * {@code maxRetries(2)} 在网络抖动时提供有限重试，避免无限重试拖垮请求线程。</p>
     *
     * @param apiKey  厂商 API Key，为空时退化为占位值以保证 Bean 可创建
     * @param baseUrl 厂商的 OpenAI 兼容端点
     * @return 配置完备的 {@link OpenAIClient}，其 {@code async()} 供 {@code openAiClientAsync} 使用
     */
    private OpenAIClient openAiClient(String apiKey, String baseUrl) {
        String key = (apiKey == null || apiKey.isBlank()) ? "sk-placeholder" : apiKey;
        return new OpenAIClientImpl(ClientOptions.builder()
                .apiKey(key)
                .baseUrl(baseUrl)
                .httpClient(SpringAiOpenAiHttpClient.builder().build())
                // 有限重试：网络抖动可自愈，但不能无限重试把请求线程拖死
                .maxRetries(2)
                .build());
    }
}

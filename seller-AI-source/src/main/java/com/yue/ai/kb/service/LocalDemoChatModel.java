package com.yue.ai.kb.service;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 本地兜底模型：没有配置有效 API Key、也没有启动 Ollama 时，
 * 仍能让前端走通完整的对话 / RAG / Agent 链路，便于演示与联调。
 *
 * <p><b>为什么存在</b>：如果直接报错，演示环境连链路都跑不通；但如果输出像真实模型，
 * 又极易被当成业务结论。因此它把检索链路「已执行」的事实回显，并明确标注【本地演示模式】，
 * <b>绝不冒充真实模型输出、不生成业务结论</b>——这是它最重要的设计约束。</p>
 *
 * <p>它只在 {@link ModelRouterService} 的降级链走到最后时被选中；输出确定，便于复现问题。
 * 注意 {@link #stream} 只返回单个 ChatResponse（本地模型无真正流式），调用方需能接受一次性到达。</p>
 */
@Component("localDemoChatModel")
public class LocalDemoChatModel implements ChatModel {

    /**
     * 生成确定性的演示回答。
     *
     * <p>问题提取口径：遍历 UserMessage，普通多轮场景取「最后一条」UserMessage 作为当前问题
     * （循环不 break，后者覆盖前者）；RAG 场景识别渲染后的模板，从【问题】段落截取，
     * 并把整段模板当作「检索链路已执行」的凭证。</p>
     *
     * <p>回答固定带演示标识与「不生成业务结论」提示，避免被误用为分析结果。</p>
     *
     * @param prompt 含系统/用户消息及 RAG 渲染结果的 Prompt
     * @return 单个 Generation 的 ChatResponse，回答文本带演示标识
     */
    @Override
    public ChatResponse call(Prompt prompt) {
        String question = "";
        String context = "";
        for (Message message : prompt.getInstructions()) {
            if (message instanceof UserMessage userMessage) {
                String text = userMessage.getText();
                if (text != null && !text.isBlank()) {
                // RAG 模板渲染后仍残留占位符或【参考资料】标题：据此识别，再取【问题】段落作为当前问题
                if (text.contains("question_answer_context") || text.contains("参考资料")) {
                    context = text;
                    int q = text.indexOf("【问题】");
                    if (q >= 0) {
                        String tail = text.substring(q + "【问题】".length());
                        question = tail.split("【")[0].trim();
                    }
                } else {
                    // 多轮时不 break，最后一条 UserMessage 覆盖前面的，即当前轮问题
                    question = text;
                }
                }
            }
        }

        StringBuilder answer = new StringBuilder();
        // 醒目标识：这是兜底输出，不是业务结论，避免被误用
        answer.append("【本地演示模式】未检测到可用的云模型或 Ollama，以下为确定性兜底输出。\n\n");
        answer.append("收到的问题：").append(shorten(question, 200)).append("\n\n");
        if (!context.isBlank()) {
            answer.append("知识库检索链路已执行，并返回了参考片段。正式环境请配置 DEEPSEEK_API_KEY / DASHSCOPE_API_KEY，或启动 Ollama 后选择对应模型。\n");
        } else {
            answer.append("当前未启用 RAG，未检索知识库。\n");
        }
        answer.append("\n提示：演示模型不会生成业务结论，避免把兜底输出误当作分析结果。");

        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer.toString()))));
    }

    /**
     * 伪流式：本地模型没有真正的逐 token 生成，直接把一次性结果包成单元素 Flux。
     *
     * @param prompt 同 {@link #call}
     * @return 只发射一个 ChatResponse 的流，订阅后立即完成
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.just(call(prompt));
    }

    /**
     * 压缩空白并按字符截断，超长加省略号，用于演示回答里回显问题。
     *
     * @param text 原文本，可为 null
     * @param max  最大字符数
     * @return 规范化且截断后的文本
     */
    private String shorten(String text, int max) {
        if (text == null) return "";
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max) + "…";
    }
}

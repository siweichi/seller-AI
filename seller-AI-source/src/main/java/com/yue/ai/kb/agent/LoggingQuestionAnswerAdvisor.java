package com.yue.ai.kb.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

/**
 * 带检索日志的 RAG Advisor 装饰器。
 *
 * <p>内部持有 {@link QuestionAnswerAdvisor} 作为 delegate，复用它的检索与模板注入逻辑。
 * 在 {@code before()} 里调用 delegate 后，从返回的 request context 中取出框架写入的
 * {@code qa_retrieved_documents}（常量 {@link QuestionAnswerAdvisor#RETRIEVED_DOCUMENTS}），
 * 打印命中文档数、文档名、相似度、kbId 与耗时。这样日志里能明确看到每次模型调用
 * 到底检索了哪些知识库文档。</p>
 *
 * <p>为什么用装饰器而不是继承：QuestionAnswerAdvisor 的构造函数是 package-private，
 * 子类无法调用 super；而 BaseAdvisor 的 before/after 接口是公开的，包装最稳。</p>
 */
@Slf4j
public class LoggingQuestionAnswerAdvisor implements BaseAdvisor {

    private final QuestionAnswerAdvisor delegate;

    public LoggingQuestionAnswerAdvisor(QuestionAnswerAdvisor delegate) {
        this.delegate = delegate;
    }

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        String query = extractUserText(request);
        long start = System.currentTimeMillis();
        // delegate 内部完成向量检索，并把结果放进返回 request 的 context
        ChatClientRequest enriched = delegate.before(request, chain);
        long cost = System.currentTimeMillis() - start;

        Object raw = enriched.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        if (!(raw instanceof List<?> docs)) {
            log.warn("[RAG-RETRIEVE] query={} noDocumentsInContext costMs={}", abbreviate(query), cost);
            return enriched;
        }
        log.info("[RAG-RETRIEVE] query={} hits={} costMs={}", abbreviate(query), docs.size(), cost);
        for (Object item : docs) {
            if (item instanceof Document doc) {
                Map<String, Object> meta = doc.getMetadata();
                log.info("[RAG-HIT] doc={} score={} kbId={} text={}",
                        meta.getOrDefault("docName", "unknown"),
                        doc.getScore(),
                        meta.getOrDefault("kbId", "?"),
                        abbreviate(doc.getText()));
            }
        }
        return enriched;
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        return delegate.after(response, chain);
    }

    @Override
    public String getName() {
        return "LoggingQuestionAnswerAdvisor";
    }

    @Override
    public int getOrder() {
        return delegate.getOrder();
    }

    /** 从 Prompt 的用户消息里取查询文本，用于日志展示。 */
    private String extractUserText(ChatClientRequest request) {
        try {
            var messages = request.prompt().getInstructions();
            for (var msg : messages) {
                if (msg instanceof UserMessage user) {
                    return user.getText();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /** 日志里只保留前 120 字符，避免整篇文档刷屏。 */
    private String abbreviate(String text) {
        if (text == null) return "";
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 120 ? oneLine : oneLine.substring(0, 120) + "…";
    }
}

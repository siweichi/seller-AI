package com.yue.ai.kb.mcp;

import com.yue.ai.kb.agent.AgentOrchestrator;
import com.yue.ai.kb.domain.AgentDtos.AgentRunRequest;
import com.yue.ai.kb.domain.AgentDtos.AgentRunResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * MCP 工具集：把 Listing Agent 暴露给外部 AI 客户端（Claude Desktop / Cursor / WorkBuddy 等）。
 *
 * <p>Spring AI MCP Server 会自动扫描本类中带 {@code @McpTool} 的方法，注册为 MCP tools。
 * 客户端调用 {@code generate_listing} 时，这里构造 AgentRunRequest 交给编排器执行，
 * 走和前端完全相同的调用链（工具取数 → RAG → 模型生成），再把成稿文本返回给客户端。</p>
 *
 * <p>注意：MCP 暴露的是「一次完整生成」能力，不做多轮对话——这与当前产品定位一致。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ListingMcpTools {

    private final AgentOrchestrator orchestrator;

    /**
     * 生成 Amazon Listing 英文成稿（含中文翻译）。
     *
     * <p>基于自家 SKU 事实、品牌卖点、竞品洞察与合规校验生成，事实来自数据库，
     * 不编造未确认参数。返回内容与前端工作台一致：9 个成稿字段 + 审计信息。</p>
     *
     * @param sku         自家 SKU 编码，例如 LS-2026-081（必填）
     * @param asin        参考竞品 ASIN，例如 B0C8X1Q2MZ（可选，缺省用默认竞品）
     * @param requirement 额外生成要求，例如"突出免打孔安装"（可选）
     * @param model       模型：qwen / deepseek / ollama（可选，缺省 qwen）
     * @return Markdown 格式的 Listing 成稿文本（字段 + 英文 + 中文翻译）
     */
    @McpTool(name = "generate_listing", description = "生成美国站 Amazon Listing 英文成稿，包含标题、商品亮点、五点描述、商品描述、后台搜索词，每个字段附中文翻译，并返回合规检查与待确认参数。所有事实来自自家 SKU 数据库，不编造参数。")
    public String generateListing(
            @McpToolParam(description = "自家 SKU 编码，例如 LS-2026-081", required = true) String sku,
            @McpToolParam(description = "参考竞品 ASIN，例如 B0C8X1Q2MZ；不传则使用默认竞品", required = false) String asin,
            @McpToolParam(description = "额外的生成要求，例如：突出免打孔安装、语气更专业", required = false) String requirement,
            @McpToolParam(description = "模型选择：qwen / deepseek / ollama；不传默认 qwen", required = false) String model) {

        String targetSku = (sku == null || sku.isBlank()) ? "LS-2026-081" : sku.trim();
        String targetAsin = (asin == null || asin.isBlank()) ? "B0C8X1Q2MZ" : asin.trim();
        String targetModel = (model == null || model.isBlank()) ? "qwen" : model.trim();

        StringBuilder input = new StringBuilder()
                .append("为 SKU ").append(targetSku)
                .append(" 生成美国站 Amazon Listing 英文成稿，包含标题、商品亮点、五点描述、商品描述、后台搜索词，并为每个字段附中文翻译。")
                .append("参考竞品 ").append(targetAsin)
                .append("，只使用可确认的卖点，禁止编造未确认参数。");
        if (requirement != null && !requirement.isBlank()) {
            input.append(" 额外要求：").append(requirement.trim());
        }

        log.info("[MCP-TOOL] generate_listing sku={} asin={} model={} requirement={}",
                targetSku, targetAsin, targetModel, requirement);

        try {
            AgentRunRequest request = new AgentRunRequest(
                    "listing-copy", input.toString(), targetModel,
                    Map.of("kbId", "kb-product"));
            AgentRunResponse response = orchestrator.run(request);
            log.info("[MCP-TOOL] generate_listing done model={} outputLen={} costMs={}",
                    response.model(), response.output().length(), response.latencyMs());
            return response.output();
        } catch (Exception e) {
            log.error("[MCP-TOOL] generate_listing failed sku={} error={}", targetSku, e.getMessage(), e);
            return "生成 Listing 失败：" + e.getMessage();
        }
    }
}

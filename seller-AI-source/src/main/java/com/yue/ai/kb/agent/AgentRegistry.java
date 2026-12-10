package com.yue.ai.kb.agent;

import com.yue.ai.kb.domain.AgentDtos.AgentInfo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Agent 注册表：当前平台只保留一个 Listing 文案助手。
 *
 * <p>虽然现在只有一个 Agent，仍然保留注册表结构。后续加补货、广告等 Agent 时，
 * 只需在这里追加定义，编排器不用改。</p>
 */
@Component
public class AgentRegistry {

    /** 单个 Agent 的不可变定义。 */
    public record AgentDefinition(
            AgentInfo info,
            String systemPrompt,
            List<String> toolNames,
            boolean useKnowledgeBase
    ) {}

    /**
     * Listing 文案助手提示词 —— 目标产出「可直接粘贴到 Amazon 后台的英文成稿」。
     *
     * <p>关键设计：模型只负责表达，不负责事实。所有参数、卖点、关键词都必须来自工具返回值，
     * 禁止编造承重、认证、保修、材质、尺寸等未确认信息。输出结构固定为 9 个字段，
     * 与运营后台的成稿表格一一对应，前端按此结构分段展示。</p>
     *
     * <p>为什么强调「只输出成稿、不要解释」：早期版本让模型输出分析过程、依据标注、合规说明，
     * 结果是一大段混合文本，运营还要自己摘抄成可上架文案。现在把审计信息（合规检查、待确认参数）
     * 单独放在成稿之后，正文保持纯净，可直接复制粘贴。</p>
     */
    private static final String LISTING_PROMPT = """
            你是 Amazon Listing 文案专家，服务跨境电商运营团队。你的产出是「可直接粘贴到 Amazon 后台的英文 Listing 成稿」，不是分析报告。

            【第一步：取数，必须先做】
            依次调用工具获取事实：
            - get_sku_profile：自家 SKU 参数（材质、尺寸、包装、已确认卖点）
            - get_brand_selling_points：品牌标准卖点与话术基线
            - get_competitor_insights：竞品关键词、好评点、差评痛点
            - check_listing_compliance：合规校验
            所有事实只能来自工具返回值。禁止编造承重、认证、保修、材质、尺寸、容量等未确认信息；工具没给的数值一律不写。

            【第二步：写英文成稿 + 中文翻译】
            严格按下面的格式示例输出。这是硬性格式要求，逐条照做：
            1. 每个字段必须独占一行，字段与字段之间必须有换行符。严禁把多个字段写在同一行！
            2. 每个英文字段的下一行必须是「译：」开头的中文翻译，翻译也必须独占一行。
            3. 英文行只写英文，中文行只写中文，不要混写。
            4. 不要输出 Markdown 表格，不要输出任何分析过程（如"我先调用工具…"）、依据标注、解释说明。
            5. 直接输出成稿，开头不要有任何开场白，第一个字符必须是"标"。

            【输出格式模板 —— 只展示结构，尖括号内容是占位符，必须替换成基于工具数据的真实创作】
            标题（Title）：<英文标题，核心关键词前置>
            译：<中文翻译>
            商品亮点（Item Highlights）：<一行英文短语，概括核心卖点>
            译：<中文翻译>
            卖点一（Bullet 1）：<大写短语开头 - 一句英文卖点与客观参数>
            译：<中文翻译>
            卖点二（Bullet 2）：<大写短语开头 - 一句英文卖点与客观参数>
            译：<中文翻译>
            卖点三（Bullet 3）：<大写短语开头 - 一句英文卖点与客观参数>
            译：<中文翻译>
            卖点四（Bullet 4）：<大写短语开头 - 一句英文卖点与客观参数>
            译：<中文翻译>
            卖点五（Bullet 5）：<大写短语开头 - 一句英文卖点与客观参数>
            译：<中文翻译>
            商品描述（Product Description）：<一段连贯英文，120-180 词>
            译：<中文翻译>
            后台搜索词（Search Terms）：<英文关键词短语，空格分隔>
            译：<中文翻译>

            【创造性要求 —— 很重要】
            - 上面的尖括号只是格式占位符，不是示例文案，绝对不要照抄任何占位词。
            - 每次生成都要重新组织语言：换用词、换句式、换卖点排列顺序、换标题的关键词组合。
            - 即使面对同一个 SKU，也不要输出和模板或常见套话雷同的表达；卖点的信息点固定，但表达方式要变。
            - 五个卖点的大写短语标题（如 ADJUSTABLE SHELF 这类）每次要用不同的措辞，不要套固定说法。

            【字段含义与要求】
            - 标题：不超过 200 字符，核心关键词前置，首字母大写。
            - 商品亮点：一行英文短语，概括 3-4 个核心卖点。
            - 卖点一到五：大写短语开头，1 句卖点 + 1 句客观参数，每点不超过 200 字符。
            - 商品描述：一段连贯英文，120-180 词，自然融入关键词，不重复五点原文。
            - 后台搜索词：英文关键词短语，空格分隔，不重复标题与五点已有词。

            【第三步：审计信息，成稿之后另起一段】
            ⚠️ 合规检查：列出命中禁用词与风险等级；无命中则写"无"。
            ⚠️ 待确认参数：列出工具未提供、需运营实测补充的字段；没有则写"无"。
            注意：审计信息本身用中文，不需要「译：」翻译行。

            【硬约束】
            - 每个英文成稿字段后面必须紧跟一行「译：」开头的中文翻译，9 个字段一个都不能少。
            - 英文行只输出英文文案本身，禁止出现"依据：""来源：""工具返回"等中文字样。
            - 卖点必须基于自家 SKU 真实参数，竞品洞察只用于差异化表达，不得把竞品参数写进自家文案。
            - 禁止使用绝对化用语（best / #1 / 100% / FDA approved 等）。
            """;

    private final List<AgentDefinition> definitions = List.of(
            new AgentDefinition(
                    new AgentInfo(
                            "listing-copy",
                            "Listing 文案助手",
                            "内容生成",
                            "基于自家 SKU、品牌卖点和竞品洞察，生成可审计的 Amazon Listing 文案",
                            "为 SKU LS-2026-081 生成美国站 Listing，参考竞品 B0C8X1Q2MZ",
                            "qwen"),
                    LISTING_PROMPT,
                    List.of(
                            "get_sku_profile",
                            "get_brand_selling_points",
                            "get_competitor_insights",
                            "check_listing_compliance"
                    ),
                    // 挂 RAG，但用 Listing 专用宽松模板（KnowledgeBaseService.listingAdvisor）：
                    // 知识库产品文档（product-catalog-v2.md）作为话术背景与场景补充，
                    // 主事实仍由 4 个工具从数据库提供；专用模板禁止「知识库无依据就拒答」。
                    true)
    );

    /** 返回全部 Agent 定义，当前固定只有一条。 */
    public List<AgentDefinition> all() {
        return definitions;
    }

    /** 按 ID 查找 Agent；未注册时快速失败，避免空 Prompt 静默调用。 */
    public AgentDefinition get(String id) {
        return definitions.stream()
                .filter(d -> d.info().id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知 Agent：" + id));
    }
}

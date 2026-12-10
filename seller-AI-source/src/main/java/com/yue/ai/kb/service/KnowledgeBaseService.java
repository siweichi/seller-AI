package com.yue.ai.kb.service;

import com.yue.ai.kb.domain.AgentDtos.KnowledgeBaseRequest;
import com.yue.ai.kb.domain.AgentDtos.SearchRequest;
import com.yue.ai.kb.domain.AgentDtos.SearchResult;
import com.yue.ai.kb.domain.DocumentEntity;
import com.yue.ai.kb.domain.KnowledgeBaseEntity;
import com.yue.ai.kb.repository.DocumentRepository;
import com.yue.ai.kb.repository.KnowledgeBaseRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 知识库全生命周期：建库 → 上传解析 → 切分 → 向量化 → 检索 → 引用溯源。
 *
 * <p><b>职责</b>：屏蔽向量库与关系库的双写细节。文档元信息（docName / kbId / chunkIndex）存 PostgreSQL，
 * 文本片段存 pgvector，两者用 docId 关联；删除时按元数据分区清理向量，避免残留。</p>
 *
 * <p><b>关键约束</b>：所有检索都带 {@code kbId} 过滤条件做「逻辑分区」，多个知识库共用一张向量表，
 * 过滤条件缺失会串库。上传（MultipartFile）与种子数据（纯文本）共用 {@link #ingest} 单一入口，
 * 保证切分、元数据、计数口径一致。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseService {

    /**
     * RAG 回答模板。注意变量占位符是 Spring AI 2.0.3 的 query 与 question_answer_context
     * （即形如 {query}、{question_answer_context} 的花括号变量）：1.x 用的是 question / context，
     * 若沿用旧写法会抛 {@code Not all variables were replaced}（模板渲染时找不到对应变量）。
     * 模板同时强制「只依据参考资料、末尾列引用、冲突要指出来源」，把幻觉控制在检索上下文内。
     */
    private static final String RAG_PROMPT = """
            你是一名严谨的电商运营知识库助手。只能依据下面的【参考资料】回答问题。
            如果资料中没有依据，直接回答"知识库中未找到相关依据"，禁止编造。
            回答末尾必须列出引用到的文档名称。

            【参考资料】
            {question_answer_context}

            【问题】
            {query}

            【回答要求】
            1. 结论先行，分点说明，不要写空话。
            2. 涉及指标、口径、数值必须来自资料原文，不得自行推算。
            3. 如果资料之间存在冲突，指出冲突并说明各自的来源。
            """;

    /**
     * Listing 生成专用的 RAG 模板（宽松版）。
     *
     * <p>与 {@link #RAG_PROMPT} 的区别：那个模板要求「只能依据参考资料、无依据就拒答」，
     * 适合纯问答场景；但 Listing Agent 的事实主来源是工具（数据库 SKU/竞品），
     * 知识库文档只是补充话术背景与适用场景。若沿用严格模板，模型会只认文档、拒绝使用
     * 工具返回的真实 SKU 数据，导致「知识库中未找到相关依据」的拒答。
     * 因此这里明确：工具数据是主事实源，参考资料用于补充；资料不全也要正常生成，
     * 禁止因资料不全而拒答。</p>
     */
    private static final String LISTING_RAG_PROMPT = """
            以下是从知识库检索到的产品参考资料，供你生成 Listing 时补充话术背景、适用场景与合规提示。

            【知识库参考资料】
            {question_answer_context}

            【使用原则】
            1. 主事实来源是工具返回的数据（SKU 参数、品牌卖点、竞品洞察），参考资料仅作补充。
            2. 若参考资料与工具数据一致，可据此丰富表达；若参考资料没有某项信息，不要拒答，
               直接基于工具数据生成即可。
            3. 禁止输出「知识库中未找到相关依据」这类拒答语句——本任务必须产出 Listing 成稿。
            4. 参考资料中的参数同样不得编造，未出现的数值一律不写。

            【用户任务】
            {query}
            """;

    private final KnowledgeBaseRepository kbRepository;
    private final DocumentRepository documentRepository;
    private final VectorStore vectorStore;

    @Value("${app.rag.chunk-size:600}") private int chunkSize;
    @Value("${app.rag.chunk-overlap:100}") private int overlap;
    @Value("${app.rag.top-k:6}") private int topK;
    @Value("${app.rag.similarity-threshold:0.05}") private double threshold;
    @Value("${app.rag.upload-dir}") private String uploadDir;

    /**
     * 启动钩子：创建上传目录并补齐 4 个默认知识库（幂等，已存在则跳过）。
     *
     * <p>失败处理：初始化异常只 warn 不中断启动，保证演示环境即使目录不可写也能启动；
     * 代价是相关功能首次使用时可能不可用。</p>
     */
    @PostConstruct
    public void init() {
        try {
            Path dir = Path.of(uploadDir);
            Files.createDirectories(dir);
            for (String kbId : List.of("kb-product", "kb-brand", "kb-compliance", "kb-sop")) {
                if (kbRepository.findById(kbId).isEmpty()) {
                    String[] meta = switch (kbId) {
                        case "kb-product" -> new String[]{"产品知识库", "产品参数、卖点、规格、包装与适用场景", "PRODUCT"};
                        case "kb-brand" -> new String[]{"品牌话术库", "品牌调性、标准化话术、禁用词与语气规范", "BRAND_SCRIPT"};
                        case "kb-compliance" -> new String[]{"平台合规规则库", "Amazon / 独立站 Listing、广告与评论合规规则", "COMPLIANCE"};
                        default -> new String[]{"运营 SOP 库", "广告、库存、备货、财务分析的标准流程与指标口径", "SOP"};
                    };
                    kbRepository.save(new KnowledgeBaseEntity(kbId, meta[0], meta[1], meta[2]));
                }
            }
        } catch (Exception e) {
            log.warn("初始化默认知识库失败：{}", e.getMessage());
        }
    }

    /**
     * 新建知识库，ID 用 "kb-" + 8 位 UUID，兼顾短小与足够随机。
     *
     * @param request 名称/描述/类型；描述缺省为空串，类型缺省 PRODUCT 并转大写归一
     * @return 持久化后的知识库实体（含生成 ID）
     */
    public KnowledgeBaseEntity create(KnowledgeBaseRequest request) {
        String id = "kb-" + UUID.randomUUID().toString().substring(0, 8);
        KnowledgeBaseEntity entity = new KnowledgeBaseEntity(
                id,
                request.name(),
                request.description() == null ? "" : request.description(),
                request.type() == null ? "PRODUCT" : request.type().toUpperCase());
        return kbRepository.save(entity);
    }

    /**
     * @return 按创建时间倒序的知识库列表，新建的排前面
     */
    public List<KnowledgeBaseEntity> list() {
        return kbRepository.findAllByOrderByCreatedAtDesc();
    }

    /**
     * 删除知识库：先按元数据清向量，再删文档记录，最后删库本身。
     *
     * <p>顺序不可颠倒：向量表没有外键约束，若先删库记录就丢了用于过滤的 kbId 语义，
     * 残留向量会变成「孤儿数据」继续被 similaritySearch 命中。</p>
     *
     * @param kbId 知识库 ID
     */
    public void delete(String kbId) {
        purgeVectors(kbId);
        documentRepository.deleteAll(documentRepository.findAllByKbId(kbId));
        kbRepository.deleteById(kbId);
    }

    /**
     * 文件上传入口：落盘 → 按扩展名解析文本 → 交给 {@link #ingest} 统一入库。
     *
     * @param kbId 目标知识库
     * @param file 上传文件（PDF 用 PagePdfDocumentReader 逐页提取，其余按 UTF-8 纯文本读取）
     * @return 切分出的片段数
     * @throws Exception 文件读写或解析失败时抛出，由 Controller 转成 4xx/5xx
     */
    public int upload(String kbId, MultipartFile file) throws Exception {
        String originalName = file.getOriginalFilename() == null ? "unnamed.txt" : file.getOriginalFilename();
        String docId = UUID.randomUUID().toString();
        Path target = Path.of(uploadDir, kbId, docId + "-" + originalName);
        Files.createDirectories(target.getParent());
        file.transferTo(target.toFile());
        String text = extractText(target.toFile(), originalName);
        return ingest(kbId, docId, originalName, target.toString(), text);
    }

    /**
     * 纯文本灌入入口，供演示种子数据与内部系统使用，无需构造 MultipartFile。
     *
     * <p>刻意与 {@link #upload} 共用 {@link #ingest}：保证切分算法、元数据字段、计数更新口径一致，
     * 避免出现「种子数据能搜到但上传文档搜不到」的口径分裂。filePath 用 inline:// 前缀标识非落盘文档。</p>
     *
     * @param kbId     目标知识库
     * @param fileName 展示用文件名
     * @param text     文档正文
     * @return 切分出的片段数
     */
    public int uploadText(String kbId, String fileName, String text) {
        return ingest(kbId, UUID.randomUUID().toString(), fileName, "inline://" + fileName, text);
    }

    /**
     * 入库核心：切分 → 打元数据 → 写向量库 → 写文档记录 → 更新知识库计数。
     *
     * <p>元数据 kbId 是向量库的「分区键」：检索与删除都按它过滤，因此必须写入每个片段；
     * chunkIndex 保留片段顺序，docId 与关系库记录关联。</p>
     *
     * <p>失败处理：知识库不存在、文档解析为空都会抛 IllegalArgumentException，由上层决定如何回执；
     * 目前向量写入与关系库写入不在同一事务，极端情况下可能双写不一致。</p>
     *
     * @param kbId     目标知识库
     * @param docId    文档 ID（调用方生成，用于关联关系库记录）
     * @param fileName 展示用文件名
     * @param filePath 落盘路径或 inline:// 伪路径
     * @param text     文档正文
     * @return 切分出的片段数
     */
    private int ingest(String kbId, String docId, String fileName, String filePath, String text) {
        KnowledgeBaseEntity kb = kbRepository.findById(kbId)
                .orElseThrow(() -> new IllegalArgumentException("知识库不存在：" + kbId));

        List<String> chunks = chunk(text);
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("文档内容为空或无法解析：" + fileName);
        }

        List<Document> documents = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("kbId", kbId);
            metadata.put("kbName", kb.getName());
            metadata.put("docId", docId);
            metadata.put("docName", fileName);
            metadata.put("chunkIndex", i);
            documents.add(new Document(chunks.get(i), metadata));
        }
        vectorStore.add(documents);

        DocumentEntity record = new DocumentEntity(docId, kbId, fileName, filePath);
        record.setChunkCount(chunks.size());
        documentRepository.save(record);

        kb.setDocCount((kb.getDocCount() == null ? 0 : kb.getDocCount()) + 1);
        kb.setVectorCount((kb.getVectorCount() == null ? 0 : kb.getVectorCount()) + chunks.size());
        kbRepository.save(kb);

        log.info("文档入库完成 kb={} file={} chunks={}", kbId, fileName, chunks.size());
        return chunks.size();
    }

    /**
     * 相似度检索：按 kbId 过滤 + topK + 相似度阈值，返回可展示的引用。
     *
     * <p>filterExpression 用字符串拼接 kbId——这里仅拼内部受控 ID（非用户输入），故无注入风险；
     * 若未来开放给外部输入应改用 FilterExpressionBuilder。score 为 null 时按 0 处理。</p>
     *
     * @param request 查询词、kbId、可选 topK（缺省用配置值）
     * @return 命中列表（文档名 + 片段 + 相似度）；无命中返回空列表
     */
    public List<SearchResult> search(SearchRequest request) {
        org.springframework.ai.vectorstore.SearchRequest sr =
                org.springframework.ai.vectorstore.SearchRequest.builder()
                        .query(request.query())
                        .topK(request.topK() == null ? topK : request.topK())
                        .similarityThreshold(threshold)
                        .filterExpression("kbId == '" + request.kbId() + "'")
                        .build();
        List<Document> hits = vectorStore.similaritySearch(sr);
        List<SearchResult> results = new ArrayList<>();
        if (hits == null) return results;
        for (Document doc : hits) {
            Map<String, Object> meta = doc.getMetadata();
            results.add(new SearchResult(
                    String.valueOf(meta.getOrDefault("docName", "unknown")),
                    doc.getText(),
                    doc.getScore() == null ? 0d : doc.getScore()));
        }
        return results;
    }

    /**
     * RAG 问答时挂到 ChatClient 上的 Advisor：kbId 作为元数据过滤条件避免串库；
     * 未指定 kbId 时过滤条件为 null，即全库检索。
     *
     * <p>模板使用 {@link #RAG_PROMPT}（2.0.3 占位符），检索参数与 {@link #search} 共用配置，
     * 保证「页面检索」与「RAG 问答」的召回口径一致。</p>
     *
     * @param kbId 知识库 ID，可为 null/空表示不限库
     * @return 配置好的 QuestionAnswerAdvisor
     */
    public QuestionAnswerAdvisor advisor(String kbId) {
        return buildAdvisor(kbId, RAG_PROMPT);
    }

    /**
     * Listing 生成专用的 RAG Advisor：检索参数与 {@link #advisor(String)} 完全一致，
     * 只把提示词换成宽松的 {@link #LISTING_RAG_PROMPT}，让知识库作为补充而非唯一依据。
     *
     * @param kbId 知识库 ID，可为 null 表示全库检索
     * @return 配置了 Listing 专用提示词的 Advisor
     */
    public org.springframework.ai.chat.client.advisor.api.BaseAdvisor listingAdvisor(String kbId) {
        QuestionAnswerAdvisor delegate = buildAdvisor(kbId, LISTING_RAG_PROMPT);
        // 包一层日志装饰器：打印每次 RAG 检索命中了哪些文档、相似度与耗时
        return new com.yue.ai.kb.agent.LoggingQuestionAnswerAdvisor(delegate);
    }

    /** 统一的 Advisor 构造逻辑，避免两个入口重复检索参数配置。 */
    private QuestionAnswerAdvisor buildAdvisor(String kbId, String promptTemplate) {
        org.springframework.ai.vectorstore.SearchRequest sr =
                org.springframework.ai.vectorstore.SearchRequest.builder()
                        .topK(topK)
                        .similarityThreshold(threshold)
                        .filterExpression(kbId == null || kbId.isBlank() ? null : "kbId == '" + kbId + "'")
                        .build();
        return QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(sr)
                .promptTemplate(new PromptTemplate(promptTemplate))
                .build();
    }

    /**
     * @return 知识库数、文档数、向量片段总数（后者按各库 vectorCount 累加）
     */
    public Map<String, Object> stats() {
        Map<String, Object> result = new HashMap<>();
        result.put("knowledgeBases", kbRepository.count());
        result.put("documents", documentRepository.count());
        result.put("vectors", kbRepository.findAll().stream()
                .mapToInt(kb -> kb.getVectorCount() == null ? 0 : kb.getVectorCount()).sum());
        return result;
    }

    /**
     * 按元数据直接删除向量，不先查后删。
     *
     * <p>设计权衡：FilterExpressionBuilder.eq("kbId", kbId) 生成结构化过滤表达式，
     * 由向量库一次性删除匹配分区的所有向量。若先 similaritySearch 拿 ID 再逐个删，
     * 既受 topK 限制删不全，又多一轮网络往返；元数据删除是原子且完整的。</p>
     *
     * @param kbId 要清理的知识库 ID
     */
    private void purgeVectors(String kbId) {
        vectorStore.delete(new FilterExpressionBuilder().eq("kbId", kbId).build());
    }

    /**
     * 按文件扩展名抽取纯文本：.pdf 用 PagePdfDocumentReader 逐页拼接，其余按 UTF-8 读取。
     *
     * @param file         已落盘的临时文件
     * @param originalName 原始文件名，仅用于判断扩展名
     * @return 文档正文
     * @throws Exception 读取失败时抛出
     */
    private String extractText(File file, String originalName) throws Exception {
        String lower = originalName.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return new PagePdfDocumentReader(file.toURI().toString()).get().stream()
                    .map(Document::getText)
                    .reduce("", (a, b) -> a + "\n" + b);
        }
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }

    /**
     * 切分算法：段落优先 + 字符数 overlap。
     *
     * <p>口径：先按空行切成段落，段落能塞进 buffer 就合并，塞不下先封块并保留尾部 overlap 个字符；
     * 单个段落超长时按 {@code chunkSize - overlap} 步长滑窗硬切。中文按「字符」切而非 token，
     * 因为这里没有精确 tokenizer，按字符切能保证不从汉字/词中间劈开，overlap 保住跨块语义衔接。</p>
     *
     * <p>边界：换行符、首尾空白统一归一化（\r\n → \n、trim），空文本返回空列表；
     * overlap 必须小于 chunkSize，否则步长为 0 会死循环（配置层面约束）。</p>
     *
     * @param text 文档正文
     * @return 片段列表，空文本返回空列表
     */
    private List<String> chunk(String text) {
        List<String> chunks = new ArrayList<>();
        // 统一换行符并去首尾空白，避免 \r\n 被残留在段落内容里影响长度判断
        String normalized = text.replace("\r\n", "\n").trim();
        if (normalized.isEmpty()) return chunks;

        String[] paragraphs = normalized.split("\n+");
        StringBuilder buffer = new StringBuilder();
        for (String paragraph : paragraphs) {
            String p = paragraph.trim();
            if (p.isEmpty()) continue;
            if (buffer.length() + p.length() > chunkSize && buffer.length() > 0) {
                chunks.add(buffer.toString().trim());
                // 保留尾部 overlap 个字符作为下一块开头，避免跨块语义断裂
                String tail = buffer.substring(Math.max(0, buffer.length() - overlap));
                buffer = new StringBuilder(tail);
            }
            if (p.length() > chunkSize) {
                // 单段超长：按字符滑窗硬切，步长取 chunkSize - overlap 以维持重叠
                for (int i = 0; i < p.length(); i += chunkSize - overlap) {
                    int end = Math.min(p.length(), i + chunkSize);
                    chunks.add(p.substring(i, end));
                    if (end == p.length()) break;
                }
                buffer.setLength(0);
            } else {
                buffer.append(p).append('\n');
            }
        }
        if (!buffer.toString().isBlank()) chunks.add(buffer.toString().trim());
        return chunks;
    }
}

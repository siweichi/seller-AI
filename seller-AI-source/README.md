# CrossBorder AI · Listing 文案助手

一个可运行的跨境电商 AI Agent 最小工程：给自家 SKU 生成美国站 Amazon Listing 英文成稿，每个字段附中文翻译，并输出合规检查与待确认参数。

技术栈：**Spring Boot 4.0 + Spring AI 2.0.3 + Java 21 + Vue3/Vite/TS**，持久化用 PostgreSQL + pgvector，模型默认走通义千问 qwen4-max（OpenAI 兼容模式）。已把同一个 Agent 暴露为 **MCP Server**，可被 WorkBuddy / Claude Desktop / Cursor 直接调用。

## 能力一览

- **单 Agent**：`listing-copy`，固定 Prompt + 4 个业务工具 + RAG + 模型生成。
- **业务工具**（数据来自 PostgreSQL 演示表）：
  - `get_sku_profile`：自家 SKU 参数、材质、尺寸、包装、卖点
  - `get_brand_selling_points`：品牌卖点与话术基线
  - `get_competitor_insights`：竞品五点、关键词、好评/差评主题
  - `check_listing_compliance`：确定性禁用词检查
- **RAG**：产品知识文档（`product-catalog-v2.md`）存于 pgvector，作为话术与场景补充；事实以工具数据为准，资料不全不拒答。
- **成稿输出**：9 个字段（标题 / 亮点 / 五点 / 描述 / 搜索词）各带中文翻译，末尾附合规检查与待确认参数。前端按三列表格展示：字段 / 英文成稿 / 中文翻译。
- **流式生成**：前端走 SSE 逐字渲染，不存在多轮会话——每次生成彼此独立。
- **全链路日志**：模型调用、工具调用、DB 查询、RAG 检索四类日志写入 `logs/knowledge-hub.log`。
- **MCP Server**：`generate_listing` 工具对外暴露，详见 [docs/MCP-USAGE.md](docs/MCP-USAGE.md)。

## 快速开始

### 1. 启动依赖服务

```bash
docker run -d --name kb-pgvector \
  -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=knowledge_hub \
  -p 5432:5432 pgvector/pgvector:pg16

docker run -d --name kb-redis -p 6379:6379 redis:7-alpine

docker exec kb-pgvector psql -U postgres -d knowledge_hub -c "CREATE EXTENSION IF NOT EXISTS vector;"
```

> Redis 依赖保留在项目里，供后续做限流/缓存/任务队列；当前 Agent 不使用对话记忆。

### 2. 配置模型 Key

创建 `src/main/resources/application-dev.yml`（**已在 .gitignore，不会进版本库**）：

```yaml
app:
  models:
    qwen:
      api-key: sk-你的DashScopeKey
      base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
      chat-model: qwen4-max
```

> 也可以改用环境变量 `DASHSCOPE_API_KEY`。注意 IDEA 会缓存启动时的环境变量——改完 Key 要**重启进程**才生效。这也是"我明明配了 Key 却报 401"的最常见原因。

### 3. 启动应用

```bash
mvn spring-boot:run          # 后端 http://localhost:8081
cd frontend && npm install && npm run dev   # 前端 http://localhost:5173
```

首次启动自动建表并灌入演示数据（SKU / 品牌卖点 / 竞品 / 关键词 / 评论）和知识库种子文档。

## 使用方式

### 前端工作台

打开 `http://localhost:5173`，选 SKU 和竞品，点「开始生成」。结果按三列表格展示，可一键复制。

### HTTP 接口

```bash
# 同步生成
curl -X POST http://localhost:8081/api/agents/run \
  -H 'Content-Type: application/json' \
  -d '{
    "agentId":"listing-copy",
    "input":"为 SKU LS-2026-081 生成美国站 Listing，参考竞品 B0C8X1Q2MZ",
    "model":"qwen",
    "params":{"kbId":"kb-product"}
  }'

# 流式生成：POST http://localhost:8081/api/agents/stream（SSE）
```

### MCP Server（给 AI 客户端用）

SSE 端点：`http://localhost:8081/sse`。客户端配置示例：

```json
{
  "mcpServers": {
    "listing-agent": {
      "type": "sse",
      "url": "http://localhost:8081/sse",
      "timeout": 120000
    }
  }
}
```

WorkBuddy 写在 `~/.workbuddy/mcp.json`；配置后需在设置里点「信任」启用。然后直接说"用 listing-agent 给 LS-2026-081 生成 Listing"即可。完整说明见 [docs/MCP-USAGE.md](docs/MCP-USAGE.md)。

工具参数：

| 参数 | 必填 | 说明 |
|---|---|---|
| `sku` | 是 | 自家 SKU 编码，如 `LS-2026-081` |
| `asin` | 否 | 竞品 ASIN，如 `B0C8X1Q2MZ` |
| `requirement` | 否 | 额外要求，如"突出免打孔安装" |
| `model` | 否 | `qwen` / `deepseek` / `ollama`，默认 `qwen` |

## 日志排查

日志同时输出到控制台和 `logs/knowledge-hub.log`（按天滚动，保留 7 天）。用前缀过滤：

```bash
grep 'MODEL-CALL'   logs/knowledge-hub.log   # 模型调用：模型名、耗时、输出长度
grep 'MODEL-STREAM' logs/knowledge-hub.log   # 流式调用：chunk 数、耗时
grep 'TOOL-CALL'    logs/knowledge-hub.log   # 工具调用：工具名、入参
grep 'DB-QUERY'     logs/knowledge-hub.log   # 数据库查询：仓储方法、参数、命中行数
grep 'RAG-RETRIEVE' logs/knowledge-hub.log   # RAG 检索：查询、命中数、耗时
grep 'RAG-HIT'      logs/knowledge-hub.log   # RAG 命中文档：文档名、相似度、kbId
```

调大日志：`application.yml` 里把 `logging.level.org.springframework.ai` 改为 DEBUG。

## 关键目录

```text
src/main/java/com/yue/ai/kb/
├── agent/        AgentOrchestrator（编排）、AgentRegistry、ListingTools（业务工具）、LoggingQuestionAnswerAdvisor（RAG 日志）
├── mcp/          ListingMcpTools（@McpTool 暴露 generate_listing）
├── config/       多模型、pgvector、种子数据
├── controller/   AgentController、ListingDataController
├── domain/       DTO 与演示实体
├── repository/   JPA 仓储
└── service/      模型路由、RAG、兜底模型/向量

src/main/resources/seed/   知识库种子文档（product-catalog-v2.md 等）
frontend/src/              Vue3 前端（ListingView.vue 三列表格）
docs/                      MCP 使用说明、面试题复盘
```

## 数据说明

`product-catalog-v2.md` 与演示表是**对齐的伪数据**，SKU 为 `LS-2026-081`（碳钢收纳架）/ `LS-2026-092`（瑜伽垫）/ `LS-2026-105`（收纳盒）。真实项目把 `ListingDataSeeder` 换成领星 ERP / 卖家精灵的同步任务即可，工具层和 Agent 层不用改。

## 安全提示

`src/main/resources/application-dev.yml` 含真实 API Key，已在 `.gitignore` 中排除。**提交前务必确认它没有被纳入版本库**：

```bash
git check-ignore -v src/main/resources/application-dev.yml
```

如果误提交过 Key，立即去 DashScope 控制台吊销并重新生成。

## 验证构建

```bash
mvn -q clean compile -DskipTests
npm --prefix frontend run build
```

# Listing Agent MCP Server 调用说明

把 Listing 文案助手暴露为 MCP Server，任何支持 MCP 的 AI 客户端（WorkBuddy、Claude Desktop、Cursor、Cline 等）都能调用它生成 Amazon Listing 成稿。

## 一、启动服务

```bash
# 后端默认 8081 端口，MCP 走同一服务
mvn spring-boot:run
```

应用启动后，MCP 端点就绪：

- **SSE 端点**：`http://localhost:8081/sse`
- **消息端点**：`http://localhost:8081/mcp/message?sessionId=xxx`（由 SSE 连接返回，不用手动拼）

> 依赖：`spring-ai-starter-mcp-server-webmvc`，协议 `sse`，超时 120s（Listing 生成含模型调用，通常 30-60 秒）。
> 配置见 `application.yml` 的 `spring.ai.mcp.server`。

## 二、暴露的工具

### `generate_listing`

生成美国站 Amazon Listing 英文成稿，每个字段附中文翻译，末尾带合规检查与待确认参数。

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sku` | string | 是 | 自家 SKU 编码，如 `LS-2026-081` |
| `asin` | string | 否 | 参考竞品 ASIN，如 `B0C8X1Q2MZ`，缺省用默认竞品 |
| `requirement` | string | 否 | 额外要求，如"突出免打孔安装、语气更专业" |
| `model` | string | 否 | `qwen` / `deepseek` / `ollama`，缺省 `qwen` |

返回：Markdown 文本，9 个成稿字段 + 2 个审计块。示例：

```
标题（Title）：SIWEICHI Adjustable Cabinet Organizer Rack...
译：SIWEICHI 可调节橱柜收纳架...
商品亮点（Item Highlights）：Height-adjustable shelf, no-drill setup...
译：层高可调、免打孔安装...
卖点一（Bullet 1）：SLIDE-TO-FIT SHELF HEIGHT - ...
译：可调层高——...
（卖点二~五、商品描述、后台搜索词）
⚠️ 合规检查：...
⚠️ 待确认参数：...
```

## 三、在客户端配置

### 方式 A：WorkBuddy / Claude Desktop / Cline（SSE 客户端）

在客户端的 MCP 配置文件里加入。WorkBuddy 的配置文件路径是 `~/.workbuddy/mcp.json`（Windows 上是 `C:\Users\79348\.workbuddy\mcp.json`）：

```json
{
  "mcpServers": {
    "listing-agent": {
      "type": "sse",
      "url": "http://localhost:8081/sse",
      "timeout": 120000,
      "disabled": false
    }
  }
}
```

- `type: "sse"` 明确指定 SSE 协议（WorkBuddy 支持，其内置连接器里就有 sse 类型）。
- `timeout: 120000`（毫秒）= 120 秒，覆盖 Listing 生成的 30-60 秒耗时。
- `disabled: false` 确保启用。

配置后重启客户端（或按客户端要求信任新 server），工具列表里就会出现 `generate_listing`。

> WorkBuddy 配置注意：自定义 MCP server 写入 `mcp.json` 后不会自动激活，需要在设置里打开自定义连接器入口，点「信任」启用新 server。

### 方式 B：Cursor

Cursor Settings → MCP → Add new MCP Server：

- Name: `listing-agent`
- Type: `sse`
- URL: `http://localhost:8081/sse`

### 方式 C：命令行验证（无客户端时）

SSE 是长连接、两步协议。最小验证流程：

1. `GET /sse`，从响应里读 `event:endpoint` 拿到消息端点（含 sessionId）。
2. `POST` 消息端点做 `initialize` 握手。
3. `POST` 消息端点调 `tools/list` / `tools/call`。

用 curl 逐步验证：

```bash
# 1. 建立 SSE 连接（会阻塞，另开终端看输出）
curl -N http://localhost:8081/sse -H 'Accept: text/event-stream'
# 返回：event:endpoint  data:/mcp/message?sessionId=xxxx

# 2. 用拿到的 sessionId 握手（新终端）
curl -X POST 'http://localhost:8081/mcp/message?sessionId=xxxx' \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test","version":"1.0"}}}'

# 3. 列工具
curl -X POST 'http://localhost:8081/mcp/message?sessionId=xxxx' \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}'

# 4. 调工具
curl -X POST 'http://localhost:8081/mcp/message?sessionId=xxxx' \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"generate_listing","arguments":{"sku":"LS-2026-081","asin":"B0C8X1Q2MZ"}}}'
```

响应通过 SSE 连接（第 1 步的终端）回流，不在 POST 的响应体里。

## 四、与前端工作台的关系

MCP 工具和前端工作台调用的是**同一个 Agent 编排器**（`AgentOrchestrator.run()`），走完全相同的链路：

```
工具取数（4 个 DB 工具）→ RAG（kb-product 知识库）→ 模型生成（qwen4-max）
```

区别只是入口：前端走 HTTP `/api/agents/run`，MCP 客户端走 `/sse` + `/mcp/message`。生成结果、日志、事实约束完全一致。

## 五、常见问题

**Q：工具列表里看不到 `generate_listing`？**
A：确认用 `@McpTool` 注解（不是 `@Tool`），且 `spring.ai.mcp.server.annotation-scanner.enabled=true`（默认开）。

**Q：调用超时？**
A：Listing 生成含模型调用，需 30-60 秒。`spring.ai.mcp.server.request-timeout` 已设为 120s。

**Q：SSE 连不上？**
A：确认后端已启动、`server.port` 正确、防火墙放行。Don't use `/mcp` GET——SSE 端点是 `/sse`。

**Q：换模型 / 换 Key？**
A：改 `application-dev.yml`（已 gitignore），那边写死了 qwen 的 key、base-url 和模型名。

**Q：想暴露更多工具？**
A：在 `ListingMcpTools` 里加方法并标 `@McpTool` 即可，扫描器会自动注册。

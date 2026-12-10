/**
 * Listing 文案助手 API 层。
 *
 * 常规请求走 axios；SSE 流式生成走 fetch，因为需要 POST + JSON 请求体并逐块读取。
 */
import axios from 'axios'

const http = axios.create({
  baseURL: '/api',
  timeout: 180000
})

/** 当前仅暴露 Listing 助手需要的接口。 */
export const api = {
  agents: () => http.get('/agents'),
  runAgent: (data: any) => http.post('/agents/run', data),
  agentStats: () => http.get('/agents/stats')
}

/** 演示数据接口：SKU、品牌卖点、竞品。 */
export const listingData = {
  skus: () => http.get('/listing/skus'),
  sku: (sku: string) => http.get(`/listing/skus/${sku}`),
  brandPoints: (brand: string) => http.get('/listing/brand-points', { params: { brand } }),
  competitors: () => http.get('/listing/competitors'),
  competitorDetail: (asin: string) => http.get(`/listing/competitors/${asin}`)
}

/**
 * 流式运行 Listing Agent。
 *
 * SSE 半包处理：reader.read() 的边界不一定按行对齐，用 buffer 暂存未完整行，
 * 只解析以 data: 开头的行。
 */
export async function streamAgent(
  payload: any,
  onChunk: (text: string) => void,
  signal?: AbortSignal
): Promise<void> {
  const response = await fetch('/api/agents/stream', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
    signal
  })
  if (!response.ok || !response.body) {
    throw new Error(`请求失败：${response.status}`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const lines = buffer.split('\n')
    buffer = lines.pop() || ''
    for (const line of lines) {
      // 关键：不能用 trim！实测后端 SSE 输出格式为「data:」+ 原始内容，
      // 冒号后没有额外分隔符。模型逐 token 输出时，空格是下一个 token 的
      // 前导字符，如「data: Adjust」「data: Cabinet」。若 trim，
      // 这些前导空格会被吃掉，拼接后变成「SIWEICHIAdjustableCabinet」单词粘连。
      // 因此只取 slice(5) 后的原样内容，仅去掉 CRLF 的 \r。
      if (!line.startsWith('data:')) continue
      let data = line.slice(5)
      if (data.endsWith('\r')) data = data.slice(0, -1)
      onChunk(data)
    }
  }
  if (buffer.startsWith('data:')) {
    let data = buffer.slice(5)
    if (data.endsWith('\r')) data = data.slice(0, -1)
    onChunk(data)
  }
}

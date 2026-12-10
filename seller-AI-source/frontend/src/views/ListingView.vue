<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>Listing 文案助手</h1>
        <p>基于自家 SKU、品牌卖点与竞品洞察，生成可审计的 Amazon Listing 文案。</p>
      </div>
    </div>

    <div class="grid">
      <div class="main-col">
        <section class="card config">
          <div class="card-title">生成参数</div>
          <div class="form-row">
            <label>
              <span>SKU</span>
              <select v-model="selectedSku" @change="onSkuChange">
                <option v-for="s in skus" :key="s.sku" :value="s.sku">{{ s.sku }} · {{ s.productName }}</option>
              </select>
            </label>
            <label>
              <span>站点</span>
              <select v-model="selectedMarketplace" @change="refreshPrompt">
                <option v-for="m in marketplaces" :key="m.code" :value="m.code">{{ m.label }}</option>
              </select>
            </label>
            <label>
              <span>模型</span>
              <select v-model="selectedModel" @change="refreshPrompt">
                <option value="qwen">通义千问 qwen4-max</option>
                <option value="deepseek">DeepSeek</option>
              </select>
            </label>
          </div>

          <div class="field">
            <span class="field-label">参考竞品 <em class="hint">（最多 {{ MAX_COMPETITORS }} 个，已选 {{ selectedCompetitors.length }}）</em></span>
            <div class="competitor-picker">
              <button type="button" class="picker-toggle" @click="competitorOpen = !competitorOpen">
                {{ selectedCompetitors.length ? selectedCompetitors.join(', ') : '选择竞品' }} <span class="caret">▾</span>
              </button>
              <div v-if="competitorOpen" class="picker-menu">
                <label v-for="c in competitors" :key="c.asin" class="picker-item" :class="{ disabled: !selectedCompetitors.includes(c.asin) && selectedCompetitors.length >= MAX_COMPETITORS }">
                  <input type="checkbox" :value="c.asin" v-model="selectedCompetitors" :disabled="!selectedCompetitors.includes(c.asin) && selectedCompetitors.length >= MAX_COMPETITORS" @change="onCompetitorChange" />
                  <span class="picker-asin">{{ c.asin }}</span>
                  <small>{{ c.brand }} · ★{{ c.rating }}</small>
                </label>
              </div>
            </div>
            <div v-if="selectedCompetitors.length" class="chips">
              <span v-for="asin in selectedCompetitors" :key="asin" class="chip" @click="removeCompetitor(asin)">{{ asin }} <b>×</b></span>
            </div>
          </div>

          <div class="field">
            <span class="field-label">任务描述 <em class="hint">（根据上面的选择自动生成，每次生成都会重新生成）</em></span>
            <textarea :value="input" rows="4" readonly />
          </div>

          <div class="actions">
            <button class="btn primary" @click="run">
              {{ streaming ? '停止生成' : '开始生成' }}
            </button>
          </div>
        </section>

        <section class="card result">
          <div class="result-head">
            <div>
              <div class="card-title">生成结果</div>
              <div class="steps">
                <span v-for="(s, i) in steps" :key="s" :class="['step', { active: i === activeStep, done: i < activeStep }]">
                  {{ i < activeStep ? '✓' : '·' }} {{ s }}
                </span>
              </div>
            </div>
            <div class="head-right">
              <div v-if="output" class="view-toggle">
                <button :class="{ on: viewMode === 'sections' }" @click="viewMode = 'sections'">分段</button>
                <button :class="{ on: viewMode === 'raw' }" @click="viewMode = 'raw'">原文</button>
              </div>
              <span class="status" :class="{ running: streaming }">{{ streaming ? '生成中' : (output ? '已完成' : '待运行') }}</span>
            </div>
          </div>
          <div v-if="error" class="error">{{ error }}</div>

          <!-- 分段视图：成稿字段用三列表格（字段 / 英文 / 中文），审计块用卡片 -->
          <template v-if="output && viewMode === 'sections'">
            <div v-if="parsed.intro" class="intro">{{ parsed.intro }}</div>

            <div v-if="draftSections.length" class="table-wrap">
              <table class="draft-table">
                <thead>
                  <tr>
                    <th class="col-no">#</th>
                    <th class="col-field">字段</th>
                    <th class="col-en">英文成稿</th>
                    <th class="col-zh">中文翻译</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="sec in draftSections" :key="sec.no">
                    <td class="col-no"><span class="sec-no">{{ sec.no }}</span></td>
                    <td class="col-field">{{ sec.title }}</td>
                    <td class="col-en"><pre>{{ sec.body }}</pre></td>
                    <td class="col-zh"><pre>{{ sec.translation || '—' }}</pre></td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div v-for="sec in auditSections" :key="sec.no" class="section audit">
              <div class="section-head">
                <span class="sec-no">{{ sec.no }}</span>
                <span class="sec-title">{{ sec.title }}</span>
              </div>
              <pre v-if="sec.body" class="sec-body">{{ sec.body }}</pre>
            </div>
          </template>

          <!-- 原文视图：保留完整原始输出 -->
          <pre v-else-if="output" class="output">{{ output }}</pre>

          <div v-else class="empty">点击「开始生成」，结果会在这里逐字输出。</div>
        </section>
      </div>

      <aside class="side">
        <section class="card panel">
          <div class="card-title">当前 SKU</div>
          <template v-if="currentSku">
            <div class="kv"><span>编码</span><b>{{ currentSku.sku }}</b></div>
            <div class="kv"><span>品牌</span><b>{{ currentSku.brand }}</b></div>
            <div class="kv"><span>类目</span><b>{{ currentSku.category }}</b></div>
            <div class="kv"><span>材质</span><b>{{ currentSku.material }}</b></div>
            <div class="kv"><span>尺寸</span><b>{{ currentSku.dimensions }}</b></div>
            <div class="kv"><span>包装</span><b>{{ currentSku.packageContents }}</b></div>
            <div class="kv"><span>确认卖点</span><b>{{ currentSku.coreFeatures }}</b></div>
          </template>
          <div v-else class="empty small">请选择 SKU</div>
        </section>

        <section class="card panel">
          <div class="card-title">品牌卖点</div>
          <div v-for="p in brandPoints" :key="p.id" class="point">
            <b>{{ p.sellingPoint }}</b>
            <small>{{ p.proof }}</small>
          </div>
          <div v-if="!brandPoints.length" class="empty small">暂无品牌卖点</div>
        </section>

        <section class="card panel">
          <div class="card-title">竞品洞察 <span class="count-badge">{{ competitorDetails.length }}</span></div>
          <div v-for="(d, i) in competitorDetails" :key="d.competitor.asin" class="competitor-block">
            <div class="comp-head">
              <span class="comp-index">{{ i + 1 }}</span>
              <b>{{ d.competitor.asin }}</b>
              <small>{{ d.competitor.brand }}</small>
            </div>
            <div class="kv"><span>售价</span><b>${{ d.competitor.price }}</b></div>
            <div class="kv"><span>评分</span><b>★ {{ d.competitor.rating }}</b></div>
            <div class="sub-title">高频关键词</div>
            <div class="tags">
              <span v-for="k in d.keywords.slice(0, 5)" :key="k.id" class="tag">{{ k.keyword }}</span>
            </div>
            <div class="sub-title">差评痛点</div>
            <div class="pain">
              <span v-for="r in d.negativeReviews.slice(0, 3)" :key="r.id">{{ r.theme }}</span>
            </div>
          </div>
          <div v-if="!competitorDetails.length" class="empty small">请选择竞品</div>
        </section>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { listingData, streamAgent } from '../api'

/**
 * 生成结果分段解析
 *
 * 目标是把模型输出切成结构化块，前端按 1/2/3… 独立卡片展示。
 * 兼容两类输出格式：
 *   1) 成稿格式（当前主用）：「标题（Title）：」「卖点一（Bullet 1）：」「商品描述（Product Description）：」
 *   2) 旧分析格式（兜底）：「①标题」「②五点描述」或「1. 标题」
 *
 * 每个成稿字段后紧跟一行「译：中文翻译」，解析时抽到 translation 字段，
 * 前端渲染成「字段 / 英文成稿 / 中文翻译」三列表格。
 *
 * 关键约束：正文里的「1. xxx」「2. xxx」是子项，不能当顶层分段。
 * 因此优先用「字段名白名单」精确匹配；只有没命中字段名时，才用圈号/连续数字兜底。
 * 流式输出每来一个 chunk 都会重新解析，因此对不完整文本必须容错。
 */
type ResultSection = { no: number; title: string; body: string; translation: string }
type ParsedResult = { intro: string; sections: ResultSection[] }
const CIRCLED = ['①', '②', '③', '④', '⑤', '⑥', '⑦', '⑧', '⑨', '⑩']

// 成稿字段白名单：中文名 -> 展示序号。顺序即成稿顺序。
// 注意：中文字符后接全角括号时 \b 不成立，故不用 \b，直接匹配字段名前缀
const FIELD_RULES: { pattern: RegExp; no: number; label: string }[] = [
  { pattern: /^标题/, no: 1, label: '标题 Title' },
  { pattern: /^商品亮点/, no: 2, label: '商品亮点 Item Highlights' },
  // 卖点一~五动态占用 3-7（见下方 bulletMatch）
  { pattern: /^商品描述/, no: 8, label: '商品描述 Product Description' },
  { pattern: /^后台搜索词/, no: 9, label: '后台搜索词 Search Terms' },
  // 审计信息固定排在成稿之后
  { pattern: /^⚠️?\s*合规检查/, no: 10, label: '合规检查' },
  { pattern: /^⚠️?\s*待确认参数/, no: 11, label: '待确认参数' },
  // 旧分析格式字段（兜底，与成稿编号不冲突即可）
  { pattern: /^五点描述/, no: 3, label: '五点描述' },
  { pattern: /^关键词建议/, no: 9, label: '关键词建议' },
]

/**
 * 文本规范化：模型有时会把多个字段连写在同一行（如「…in商品亮点（Item Highlights）：…卖点一（Bullet 1）：…」），
 * 导致按行解析失效。这里在字段名标记和「译：」前强制补换行；已经换行的不受影响。
 */
function normalizeOutput(raw: string): string {
  // 在字段名标记前补换行：把「…abc商品亮点（Item Highlights）：…」拆成两行。
  // 用捕获组保留前一个字符，若它已是换行则不再插入。
  const breakBefore = (source: string) => {
    const re = new RegExp('(^|[^\\n])(' + source + ')', 'g')
    return (text: string) => text.replace(re, (_m, prev, mark) => (prev === '' ? '' : prev + '\n') + mark)
  }
  let t = raw
  // 各类字段标记（含括号英文名与冒号），标题单独处理
  t = breakBefore('标题\\s*[（(][^）)]*[）)]?\\s*[:：]')(t)
  t = breakBefore('商品亮点\\s*[（(][^）)]*[）)]?\\s*[:：]')(t)
  t = breakBefore('卖点[一二三四五1-5]\\s*[（(][^）)]*[）)]?\\s*[:：]')(t)
  t = breakBefore('商品描述\\s*[（(][^）)]*[）)]?\\s*[:：]')(t)
  t = breakBefore('后台搜索词\\s*[（(][^）)]*[）)]?\\s*[:：]')(t)
  t = breakBefore('[⚠️]*\\s*合规检查\\s*[:：]')(t)
  t = breakBefore('[⚠️]*\\s*待确认参数\\s*[:：]')(t)
  // 「译：」前补换行，避免黏在英文行尾
  t = breakBefore('译\\s*[:：]')(t)
  return t
}

function parseResult(rawText: string): ParsedResult {
  if (!rawText) return { intro: '', sections: [] }
  const text = normalizeOutput(rawText)
  const lines = text.split('\n')
  const sections: ResultSection[] = []
  const introLines: string[] = []
  let current: ResultSection | null = null

  // 行首「字段名：」或「①/1. 」的通用正则
  const headRe = /^\s*(?:\*\*)?([①②③④⑤⑥⑦⑧⑨⑩]|\d{1,2})\s*[.、．)]?\s*(?:\*\*)?\s*(.*)$/

  for (const line of lines) {
    const trimmed = line.trim()
    let matched = false

    // 「译：」行：归入当前段的中文翻译，不进英文正文
    const transMatch = trimmed.match(/^译\s*[:：]\s*(.*)$/)
    if (transMatch && current) {
      current.translation += (current.translation ? '\n' : '') + transMatch[1].trim()
      continue
    }

    // 卖点一~五特殊处理：解析中文/数字序号，映射为 3-7 号块，标题「卖点 N」
    const bulletMatch = trimmed.match(/^卖点([一二三四五1-5])/)
    if (bulletMatch && /[:：]/.test(trimmed)) {
      const cnMap: Record<string, number> = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5 }
      const bNo = cnMap[bulletMatch[1]] ?? parseInt(bulletMatch[1], 10)
      const colonIdx = trimmed.search(/[:：]/)
      current = { no: bNo + 2, title: `卖点 ${bNo} Bullet ${bNo}`, body: trimmed.slice(colonIdx + 1).trim(), translation: '' }
      sections.push(current)
      continue
    }

    // 优先匹配成稿字段白名单（要求带冒号，避免误伤正文）
    for (const rule of FIELD_RULES) {
      if (/[:：]/.test(trimmed) && rule.pattern.test(trimmed)) {
        // 取冒号后的内容作为正文首行
        const colonIdx = trimmed.search(/[:：]/)
        const afterColon = trimmed.slice(colonIdx + 1).trim()
        current = { no: rule.no, title: rule.label, body: afterColon, translation: '' }
        sections.push(current)
        matched = true
        break
      }
    }
    if (matched) continue

    // 兜底：圈号编号（旧格式），仅当编号连续时接受
    const m = line.match(headRe)
    const isCircled = m && CIRCLED.includes(m[1])
    if (isCircled) {
      const no = CIRCLED.indexOf(m[1]) + 1
      if (no === sections.length + 1) {
        const rest = (m[2] || '').trim()
        const parenMatch = rest.match(/^(.*?)\s*[（(](.*)[）)]\s*$/)
        const cleanTitle = parenMatch ? parenMatch[1].trim() : rest
        const note = parenMatch ? `（${parenMatch[2]}）` : ''
        current = { no, title: cleanTitle || `第${no}部分`, body: note, translation: '' }
        sections.push(current)
        continue
      }
    }

    // 其余行归入当前段或导语
    if (current) {
      current.body += (current.body ? '\n' : '') + line
    } else {
      introLines.push(line)
    }
  }

  // 若没有识别到任何分段（例如模型自由发挥），退化为单段原文展示
  if (!sections.length) {
    return {
      intro: '',
      sections: [{ no: 1, title: '生成结果', body: text.trim(), translation: '' }]
    }
  }
  return { intro: introLines.join('\n').trim(), sections }
}

const MAX_COMPETITORS = 10
const marketplaces = [
  { code: 'US', label: '美国站' },
  { code: 'UK', label: '英国站' },
  { code: 'DE', label: '德国站' },
  { code: 'FR', label: '法国站' },
  { code: 'JP', label: '日本站' }
]

const skus = ref<any[]>([])
const competitors = ref<any[]>([])
const brandPoints = ref<any[]>([])
const competitorDetails = ref<any[]>([])
const selectedSku = ref('')
const selectedMarketplace = ref('US')
const selectedModel = ref<'qwen' | 'deepseek'>('qwen')
const selectedCompetitors = ref<string[]>([])
const competitorOpen = ref(false)
const input = ref('')
const output = ref('')
const error = ref('')
const streaming = ref(false)
// 结果视图：分段（默认，按 1/2/3/4/5 拆块）/ 原文
const viewMode = ref<'sections' | 'raw'>('sections')
// 随流式输出实时重新解析，保证边生成边分段
const parsed = computed(() => parseResult(output.value))
// 成稿字段（1-9）进表格，审计信息（10+）单独卡片展示
const draftSections = computed(() => parsed.value.sections.filter(s => s.no <= 9))
const auditSections = computed(() => parsed.value.sections.filter(s => s.no >= 10))
const activeStep = ref(0)
const steps = ['读取 SKU', '检索品牌卖点', '调用竞品洞察', '生成并校验']

let controller: AbortController | null = null

const currentSku = computed(() => skus.value.find(s => s.sku === selectedSku.value))

/** 根据当前选择动态生成任务描述，站点/竞品/SKU 变化都会重新拼装 */
function buildPrompt() {
  const sku = selectedSku.value || 'LS-2026-081'
  const site = marketplaces.find(m => m.code === selectedMarketplace.value)?.label || '美国站'
  const asins = selectedCompetitors.value.length
    ? selectedCompetitors.value.join('、')
    : '暂无指定竞品'
  const modelName = selectedModel.value === 'qwen' ? '通义千问' : 'DeepSeek'
  return `使用 ${modelName} 为 SKU ${sku} 生成${site} Amazon Listing 英文成稿，包含标题、商品亮点、五点描述、商品描述、后台搜索词，每个字段附中文翻译。参考竞品：${asins}（共 ${selectedCompetitors.value.length} 个）。只使用可确认的卖点，禁止编造未确认参数。`
}

/** 选择变化时同步任务描述 */
function refreshPrompt() {
  input.value = buildPrompt()
}

function onSkuChange() {
  // 切换 SKU 时站点跟随该 SKU 的默认站点，其余选择保留
  selectedMarketplace.value = currentSku.value?.marketplace || 'US'
  refreshPrompt()
  void syncBrandPoints()
}

function onCompetitorChange() {
  competitorOpen.value = false
  refreshPrompt()
  void syncCompetitorDetails()
}

function removeCompetitor(asin: string) {
  selectedCompetitors.value = selectedCompetitors.value.filter(a => a !== asin)
  refreshPrompt()
  void syncCompetitorDetails()
}

async function syncBrandPoints() {
  const sku = currentSku.value
  brandPoints.value = sku
    ? (await listingData.brandPoints(sku.brand)).data
    : []
}

/** 并发加载所有选中竞品的详情（最多 10 个） */
async function syncCompetitorDetails() {
  const asins = selectedCompetitors.value.slice(0, MAX_COMPETITORS)
  const results = await Promise.all(
    asins.map(asin => listingData.competitorDetail(asin).then(r => r.data).catch(() => null))
  )
  competitorDetails.value = results.filter(Boolean)
}

async function syncContext() {
  await Promise.all([syncBrandPoints(), syncCompetitorDetails()])
}

async function loadBase() {
  try {
    const [skuRes, compRes] = await Promise.all([
      listingData.skus(),
      listingData.competitors()
    ])
    skus.value = skuRes.data
    competitors.value = compRes.data
    if (skus.value.length) {
      selectedSku.value = skus.value[0].sku
      selectedMarketplace.value = skus.value[0].marketplace || 'US'
    }
    if (competitors.value.length) selectedCompetitors.value = [competitors.value[0].asin]
    refreshPrompt()
    await syncContext()
  } catch (e: any) {
    error.value = '加载演示数据失败：' + (e.message || e)
  }
}

async function run() {
  if (streaming.value) {
    controller?.abort()
    streaming.value = false
    return
  }
  // 每次开始生成都根据当前选择重新生成任务描述
  refreshPrompt()
  const prompt = input.value.trim()
  output.value = ''
  error.value = ''
  streaming.value = true
  activeStep.value = 0
  controller = new AbortController()
  const timer = window.setInterval(() => {
    if (activeStep.value < steps.length) activeStep.value++
  }, 900)

  try {
    await streamAgent(
      {
        agentId: 'listing-copy',
        input: prompt,
        model: selectedModel.value,
        params: { kbId: 'kb-product' }
      },
      chunk => { output.value += chunk },
      controller.signal
    )
  } catch (e: any) {
    if (e.name !== 'AbortError') {
      error.value = '生成失败：' + (e.message || e)
    }
  } finally {
    window.clearInterval(timer)
    activeStep.value = steps.length
    streaming.value = false
    controller = null
  }
}

onMounted(loadBase)
</script>

<style scoped>
.page { max-width: 1280px; margin: 0 auto; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 18px; }
.page-head h1 { font-size: 20px; margin: 0 0 4px; font-weight: 600; }
.page-head p { margin: 0; color: #6b7280; font-size: 13px; }
.grid { display: grid; grid-template-columns: minmax(0, 1fr) 310px; gap: 16px; align-items: start; }
.card { background: #fff; border: 1px solid #e6e8ef; border-radius: 14px; box-shadow: 0 8px 26px rgba(30,41,59,.05); }
.config, .result, .panel { padding: 16px 18px; }
.card-title { font-size: 13px; font-weight: 600; margin-bottom: 12px; }
.form-row { display: grid; grid-template-columns: 1.4fr .7fr .9fr; gap: 12px; margin-bottom: 14px; }
label { display: block; }
label > span, .field-label { display: block; font-size: 12px; color: #6b7280; margin-bottom: 6px; }
select, input, textarea { width: 100%; border: 1px solid #e2e5ec; border-radius: 9px; padding: 9px 11px; font: inherit; font-size: 13px; color: #1b2233; background: #fff; outline: none; }
select:focus, textarea:focus, input:focus { border-color: #5b6cff; }
textarea { resize: vertical; line-height: 1.6; }
.field { margin-bottom: 14px; }
.hint { font-style: normal; font-weight: 400; color: #98a2b3; font-size: 11px; }
/* 竞品下拉多选 */
.competitor-picker { position: relative; }
.picker-toggle { width: 100%; text-align: left; border: 1px solid #e2e5ec; border-radius: 9px; padding: 9px 11px; font: inherit; font-size: 13px; color: #1b2233; background: #fff; cursor: pointer; }
.picker-toggle:hover { border-color: #5b6cff; }
.caret { float: right; color: #98a2b3; }
.picker-menu { position: absolute; z-index: 20; top: calc(100% + 4px); left: 0; right: 0; max-height: 220px; overflow: auto; background: #fff; border: 1px solid #e2e5ec; border-radius: 9px; box-shadow: 0 10px 28px rgba(30,41,59,.12); padding: 4px; }
.picker-item { display: flex; align-items: center; gap: 8px; padding: 7px 9px; border-radius: 7px; cursor: pointer; font-size: 12px; }
.picker-item:hover { background: #f4f6ff; }
.picker-item.disabled { opacity: .45; cursor: not-allowed; }
.picker-item input { width: auto; padding: 0; }
.picker-asin { font-weight: 500; }
.picker-item small { color: #98a2b3; margin-left: auto; }
.chips { display: flex; gap: 6px; flex-wrap: wrap; margin-top: 8px; }
.chip { font-size: 11px; padding: 3px 8px; border-radius: 999px; background: #eef0ff; color: #5b6cff; cursor: pointer; }
.chip b { font-weight: 400; margin-left: 2px; }
.actions { display: flex; align-items: center; gap: 10px; }
.btn { border: 1px solid #e2e5ec; background: #fff; color: #1b2233; border-radius: 9px; padding: 8px 13px; font-size: 12px; cursor: pointer; }
.btn:hover { border-color: #5b6cff; color: #5b6cff; }
.btn.primary { background: #5b6cff; border-color: #5b6cff; color: #fff; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
.result { margin-top: 16px; min-height: 280px; }
.result-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.steps { display: flex; gap: 6px; flex-wrap: wrap; }
.step { font-size: 11px; padding: 3px 8px; border-radius: 999px; border: 1px solid #e6e8ef; color: #98a2b3; }
.step.active { color: #5b6cff; border-color: #5b6cff; }
.step.done { color: #16a34a; border-color: #16a34a; background: #eaf8f0; }
.status { font-size: 11px; padding: 4px 9px; border-radius: 999px; background: #f1f5f9; color: #6b7280; }
.status.running { background: #eef0ff; color: #5b6cff; }
.output { white-space: pre-wrap; word-break: break-word; background: #f9fafc; border: 1px solid #e6e8ef; border-radius: 11px; padding: 14px; font-size: 13px; line-height: 1.75; max-height: 520px; overflow: auto; margin: 14px 0 0; }
/* 结果视图切换 */
.head-right { display: flex; align-items: center; gap: 10px; }
.view-toggle { display: flex; border: 1px solid #e6e8ef; border-radius: 9px; overflow: hidden; }
.view-toggle button { border: 0; background: #fff; color: #6b7280; font-size: 11px; padding: 5px 11px; cursor: pointer; }
.view-toggle button.on { background: #5b6cff; color: #fff; }
/* 分段视图 */
.intro { background: #f9fafc; border: 1px solid #e6e8ef; border-radius: 11px; padding: 12px 14px; font-size: 12.5px; line-height: 1.75; color: #475569; margin-top: 14px; white-space: pre-wrap; }
.section { border: 1px solid #e6e8ef; border-radius: 11px; margin-top: 12px; overflow: hidden; }
.section-head { display: flex; align-items: center; gap: 9px; padding: 9px 14px; background: #f4f6ff; border-bottom: 1px solid #e6e8ef; }
.sec-no { display: inline-flex; align-items: center; justify-content: center; width: 21px; height: 21px; border-radius: 50%; background: #5b6cff; color: #fff; font-size: 11px; font-weight: 600; flex: none; }
.sec-title { font-size: 13px; font-weight: 600; color: #1b2233; }
.sec-body { white-space: pre-wrap; word-break: break-word; margin: 0; padding: 12px 14px; font-size: 12.5px; line-height: 1.75; color: #283044; max-height: 320px; overflow: auto; }
/* 三列成稿表格：字段 / 英文成稿 / 中文翻译 */
.table-wrap { margin-top: 14px; border: 1px solid #e6e8ef; border-radius: 11px; overflow: hidden; }
.draft-table { width: 100%; border-collapse: collapse; table-layout: fixed; font-size: 12.5px; }
.draft-table th { background: #f4f6ff; color: #1b2233; font-weight: 600; text-align: left; padding: 9px 12px; border-bottom: 1px solid #e6e8ef; font-size: 12px; }
.draft-table td { padding: 10px 12px; border-bottom: 1px solid #eef0f5; vertical-align: top; }
.draft-table tr:last-child td { border-bottom: 0; }
.draft-table tr:hover td { background: #fafbff; }
.col-no { width: 40px; text-align: center; }
.col-field { width: 150px; color: #5b6cff; font-weight: 500; }
.col-en { width: 46%; }
.col-zh { width: auto; color: #475569; }
.draft-table pre { white-space: pre-wrap; word-break: break-word; margin: 0; font: inherit; line-height: 1.7; }
.col-zh pre { font-size: 12px; }
/* 审计信息块（合规检查/待确认参数）：琥珀色弱化，与可上架正文区分 */
.section.audit { border-color: #fde68a; }
.section.audit .section-head { background: #fffbeb; border-bottom-color: #fde68a; }
.section.audit .sec-no { background: #f59e0b; }
.empty { color: #98a2b3; font-size: 13px; padding: 26px 4px; text-align: center; }
.empty.small { padding: 12px 2px; font-size: 12px; }
.error { color: #dc2626; background: #fef2f2; border-radius: 9px; padding: 9px 12px; font-size: 12px; margin-top: 12px; }
.side { display: flex; flex-direction: column; gap: 14px; }
.panel { padding: 15px 16px; }
.kv { display: flex; justify-content: space-between; gap: 10px; font-size: 11px; padding: 6px 0; border-bottom: 1px dashed #e6e8ef; }
.kv:last-child { border-bottom: 0; }
.kv span { color: #6b7280; }
.kv b { font-weight: 500; text-align: right; }
.point { padding: 7px 0; border-bottom: 1px dashed #e6e8ef; }
.point b { display: block; font-size: 12px; font-weight: 500; }
.point small { display: block; color: #98a2b3; font-size: 11px; }
.count-badge { display: inline-flex; align-items: center; justify-content: center; min-width: 18px; height: 18px; padding: 0 5px; border-radius: 999px; background: #eef0ff; color: #5b6cff; font-size: 11px; margin-left: 4px; }
.competitor-block { padding: 10px 0; border-bottom: 1px dashed #e6e8ef; }
.competitor-block:last-child { border-bottom: 0; }
.comp-head { display: flex; align-items: center; gap: 7px; margin-bottom: 6px; }
.comp-head b { font-size: 12px; font-weight: 600; }
.comp-head small { color: #98a2b3; font-size: 10px; margin-left: auto; }
.comp-index { display: inline-flex; align-items: center; justify-content: center; width: 18px; height: 18px; border-radius: 5px; background: #f4f6ff; color: #5b6cff; font-size: 10px; font-weight: 600; flex: none; }
.sub-title { font-size: 11px; color: #6b7280; margin: 10px 0 5px; }
.tags { display: flex; gap: 5px; flex-wrap: wrap; }
.tag { font-size: 10px; padding: 3px 7px; border-radius: 999px; background: #eef0ff; color: #5b6cff; }
.pain { display: flex; gap: 5px; flex-wrap: wrap; }
.pain span { font-size: 10px; padding: 3px 7px; border-radius: 999px; background: #fff7e6; color: #d97706; }
@media (max-width: 1050px) { .grid { grid-template-columns: 1fr; } .side { display: grid; grid-template-columns: repeat(2, 1fr); } }
@media (max-width: 700px) { .form-row { grid-template-columns: 1fr; } .side { grid-template-columns: 1fr; } }
</style>

<template>
  <div class="zr-page">
    <el-row :gutter="16">
      <el-col :span="9">
        <div class="zr-card" style="height: calc(100vh - 140px); display:flex; flex-direction:column; padding:0">
          <div class="zr-chat-head">
            <b>AI 智能问数</b>
            <div style="display:flex; gap:6px">
              <el-tag size="small" type="info" effect="plain">{{ engineLabel }}</el-tag>
              <el-tag size="small" type="success" effect="plain">只读 · 人工确认</el-tag>
            </div>
          </div>
          <div class="zr-chat-body" ref="body">
            <div v-for="(m, i) in messages" :key="i" :class="['zr-msg', m.role]">
              <div class="zr-bubble">
                <div v-if="m.role === 'ai' && m.blocked" style="color:#dc2626">
                  <b>已拦截：</b>{{ m.blockReason }}
                </div>
                <div v-else-if="m.role === 'ai'">{{ m.explanation || '已生成查询结果，请确认执行。' }}</div>
                <div v-else>{{ m.content }}</div>
              </div>
            </div>
          </div>
          <div class="zr-chat-foot">
            <div class="zr-chips">
              <el-tag v-for="q in suggestions" :key="q" size="small" effect="plain" class="zr-chip" @click="ask(q)">{{ q }}</el-tag>
            </div>
            <el-input v-model="question" placeholder="例如：统计各分类商品数量" @keyup.enter="ask()">
              <template #append><el-button type="primary" :loading="loading" @click="ask()">提问</el-button></template>
            </el-input>
          </div>
        </div>
      </el-col>
      <el-col :span="15">
        <div class="zr-card" style="min-height: calc(100vh - 140px)">
          <div class="zr-card-title">
            查询结果
            <el-radio-group v-model="viewMode" size="small" style="margin-left:auto">
              <el-radio-button value="chart">图表</el-radio-button>
              <el-radio-button value="table">明细表</el-radio-button>
            </el-radio-group>
          </div>
          <div v-if="result">
            <div class="zr-muted" style="font-size:12px;margin-bottom:10px" v-if="result.sql">
              SQL：<code>{{ result.sql }}</code>
            </div>
            <div v-if="viewMode === 'chart' && result.chartType !== 'table'" ref="chart" style="height:420px"></div>
            <el-table v-else :data="result.rows || []" size="small" stripe border max-height="440">
              <el-table-column v-for="c in result.columns || []" :key="c" :prop="c" :label="c" sortable show-overflow-tooltip />
            </el-table>
            <div class="zr-muted" style="font-size:12px;margin-top:10px">
              共 {{ result.rowCount }} 行 · 耗时 {{ result.costMs }} ms · 已通过只读安全护栏校验
            </div>
          </div>
          <el-empty v-else description="请在左侧输入自然语言问题，AI 生成 SQL 并经人工确认后展示结果" />
        </div>
      </el-col>
    </el-row>

    <SqlConfirmDialog v-model:visible="dialogVisible" :preview="preview" :loading="confirming" @confirm="doConfirm" />
  </div>
</template>

<script setup>
import { ref, nextTick, watch } from 'vue'
import * as echarts from 'echarts'
import { api } from '../api'
import { ElMessage } from 'element-plus'
import SqlConfirmDialog from '../components/SqlConfirmDialog.vue'

const suggestions = [
  '统计各分类商品数量',
  '找出操作失败次数较多的商品',
  '生成本月异常记录汇总',
  '统计失败原因分布',
  '删除所有失败商品'
]
const question = ref('')
const messages = ref([])
const preview = ref({})
const result = ref(null)
const dialogVisible = ref(false)
const loading = ref(false)
const confirming = ref(false)
const viewMode = ref('chart')
const engineLabel = ref('AI 引擎')
const body = ref(), chart = ref()

watch(viewMode, async v => { if (v === 'chart' && result.value) { await nextTick(); renderChart() } })

async function ask(q) {
  const text = (q || question.value || '').trim()
  if (!text) return
  question.value = ''
  messages.value.push({ role: 'user', content: text })
  loading.value = true
  try {
    const p = await api.aiPreview(text)
    if (p.provider) engineLabel.value = p.provider
    if (!p.allowed) {
      messages.value.push({ role: 'ai', blocked: true, blockReason: p.blockReason })
      ElMessage.warning('SQL 已被安全护栏拦截')
    } else {
      preview.value = p
      dialogVisible.value = true
      messages.value.push({ role: 'ai', explanation: p.explanation })
    }
  } finally {
    loading.value = false
    await nextTick()
    if (body.value) body.value.scrollTop = body.value.scrollHeight
  }
}

async function doConfirm() {
  confirming.value = true
  try {
    result.value = await api.aiConfirm(preview.value.previewToken)
    dialogVisible.value = false
    viewMode.value = result.value.chartType === 'table' ? 'table' : 'chart'
    ElMessage.success('查询完成，共 ' + result.value.rowCount + ' 行')
    if (viewMode.value === 'chart') await nextTick(), renderChart()
  } finally { confirming.value = false }
}

function renderChart() {
  if (!chart.value || !result.value) return
  const r = result.value
  const cats = (r.rows || []).map(x => x[r.xAxis] ?? '')
  const vals = (r.rows || []).map(x => Number(x[r.yAxis] ?? 0))
  const palette = ['#2563EB', '#16A34A', '#EA580C', '#7C3AED', '#0891B2', '#DC2626']
  const opt = {
    tooltip: { trigger: r.chartType === 'pie' ? 'item' : 'axis' },
    legend: r.chartType === 'pie' ? { bottom: 0 } : undefined,
    grid: { left: 60, right: 30, top: 40, bottom: 70 },
    xAxis: r.chartType === 'pie' ? undefined : { type: 'category', data: cats, axisLabel: { rotate: 20, fontSize: 11 } },
    yAxis: r.chartType === 'pie' ? undefined : { type: 'value' },
    series: [{
      type: r.chartType === 'line' ? 'line' : r.chartType === 'pie' ? 'pie' : 'bar',
      name: r.yAxis,
      data: r.chartType === 'pie' ? cats.map((c, i) => ({ name: c, value: vals[i], itemStyle: { color: palette[i % palette.length] } })) : vals,
      itemStyle: { color: '#2563EB', borderRadius: [4, 4, 0, 0] },
      smooth: true
    }]
  }
  echarts.init(chart.value).setOption(opt)
}
</script>

<style scoped>
.zr-chat-head { display:flex; align-items:center; justify-content:space-between; padding:14px 18px; border-bottom:1px solid #e5e7eb; }
.zr-chat-body { flex:1; overflow-y:auto; padding:16px; background:#fafbfd; }
.zr-msg { display:flex; margin-bottom:12px; }
.zr-msg.user { justify-content:flex-end; }
.zr-bubble { max-width:86%; padding:10px 14px; border-radius:10px; font-size:13px; line-height:1.6; }
.zr-msg.user .zr-bubble { background:#2563EB; color:#fff; }
.zr-msg.ai .zr-bubble { background:#fff; border:1px solid #e5e7eb; color:#1f2937; }
.zr-chat-foot { border-top:1px solid #e5e7eb; padding:12px 14px; }
.zr-chips { display:flex; flex-wrap:wrap; gap:6px; margin-bottom:10px; }
.zr-chip { cursor:pointer; }
</style>

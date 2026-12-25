<template>
  <div class="zr-page">
    <div class="zr-kpi-grid">
      <div class="zr-kpi"><div class="zr-kpi-label">商品总数</div><div class="zr-kpi-value">{{ data.productCount || 0 }}</div></div>
      <div class="zr-kpi"><div class="zr-kpi-label">操作流水</div><div class="zr-kpi-value">{{ data.opLogCount || 0 }}</div></div>
      <div class="zr-kpi"><div class="zr-kpi-label">异常总数</div><div class="zr-kpi-value" style="color:#dc2626">{{ data.anomalyTotal || 0 }}</div></div>
      <div class="zr-kpi"><div class="zr-kpi-label">待处理异常</div><div class="zr-kpi-value" style="color:#ea580c">{{ data.anomalyPending || 0 }}</div></div>
    </div>

    <el-row :gutter="16">
      <el-col :span="8">
        <div class="zr-card">
          <div class="zr-card-title">商品分类分布</div>
          <div ref="pie" style="height:260px"></div>
        </div>
      </el-col>
      <el-col :span="8">
        <div class="zr-card">
          <div class="zr-card-title">异常类型分布</div>
          <div ref="bar" style="height:260px"></div>
        </div>
      </el-col>
      <el-col :span="8">
        <div class="zr-card">
          <div class="zr-card-title">近 30 天异常趋势</div>
          <div ref="line" style="height:260px"></div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="10">
        <div class="zr-card">
          <div class="zr-card-title">失败次数最多的商品</div>
          <div ref="rank" style="height:250px"></div>
        </div>
      </el-col>
      <el-col :span="14">
        <div class="zr-card">
          <div class="zr-card-title">最近导入批次</div>
          <el-table :data="data.recentBatches || []" size="small" stripe>
            <el-table-column prop="batchNo" label="批次号" />
            <el-table-column prop="fileName" label="文件名" show-overflow-tooltip />
            <el-table-column prop="totalRows" label="总行数" width="80" />
            <el-table-column prop="successRows" label="成功" width="70" />
            <el-table-column prop="failRows" label="失败" width="70" />
            <el-table-column prop="createTime" label="导入时间" width="160" />
          </el-table>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, onMounted, nextTick } from 'vue'
import * as echarts from 'echarts'
import { api } from '../api'

const data = ref({})
const pie = ref(), bar = ref(), line = ref(), rank = ref()
const palette = ['#2563EB', '#16A34A', '#EA580C', '#7C3AED', '#0891B2', '#DC2626']

onMounted(async () => {
  data.value = await api.dashboard()
  await nextTick()
  renderAll()
})

function renderAll() {
  const d = data.value
  const base = { tooltip: { trigger: 'axis' }, grid: { left: 48, right: 20, top: 30, bottom: 50 } }
  echarts.init(pie.value).setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { fontSize: 11 } },
    series: [{ type: 'pie', radius: ['42%', '68%'], center: ['50%', '44%'],
      data: (d.categoryDistribution || []).map((x, i) => ({ ...x, itemStyle: { color: palette[i % palette.length] } })),
      label: { formatter: '{b}: {c}' } }]
  })
  echarts.init(bar.value).setOption({
    ...base,
    xAxis: { type: 'category', data: (d.anomalyByType || []).map(x => x.name), axisLabel: { fontSize: 10, rotate: 20 } },
    yAxis: { type: 'value' },
    series: [{ type: 'bar', barMaxWidth: 36, data: (d.anomalyByType || []).map(x => x.value), itemStyle: { color: '#DC2626', borderRadius: [4, 4, 0, 0] } }]
  })
  echarts.init(line.value).setOption({
    ...base,
    xAxis: { type: 'category', data: (d.anomalyTrend || []).map(x => x.name.slice(5)), axisLabel: { fontSize: 10 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{ type: 'line', smooth: true, data: (d.anomalyTrend || []).map(x => x.value), itemStyle: { color: '#2563EB' }, areaStyle: { color: '#e6f1fb' } }]
  })
  const top = d.topFailedProducts || []
  echarts.init(rank.value).setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 110, right: 30, top: 20, bottom: 30 },
    xAxis: { type: 'value', minInterval: 1 },
    yAxis: { type: 'category', data: top.map(x => x.name).reverse(), axisLabel: { fontSize: 11 } },
    series: [{ type: 'bar', barMaxWidth: 18, data: top.map(x => x.value).reverse(), itemStyle: { color: '#EA580C', borderRadius: [0, 4, 4, 0] } }]
  })
}
</script>

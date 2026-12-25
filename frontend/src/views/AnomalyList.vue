<template>
  <div class="zr-page">
    <div class="zr-card">
      <div class="zr-card-title">异常筛选</div>
      <el-form :model="q" inline size="small">
        <el-form-item><el-input v-model="q.keyword" placeholder="编码 / 名称 / 异常编号" clearable style="width:200px" /></el-form-item>
        <el-form-item>
          <el-select v-model="q.anomalyType" placeholder="异常类型" clearable style="width:140px">
            <el-option label="新增失败" value="CREATE_FAILED" />
            <el-option label="修改失败" value="UPDATE_FAILED" />
            <el-option label="删除失败" value="DELETE_FAILED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="q.status" placeholder="状态" clearable style="width:120px">
            <el-option label="待处理" value="PENDING" />
            <el-option label="处理中" value="PROCESSING" />
            <el-option label="已解决" value="RESOLVED" />
            <el-option label="已忽略" value="IGNORED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="q.severity" placeholder="等级" clearable style="width:100px">
            <el-option label="HIGH" value="HIGH" />
            <el-option label="MEDIUM" value="MEDIUM" />
            <el-option label="LOW" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="~"
            start-placeholder="开始" end-placeholder="结束" style="width:230px" @change="onDate" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="zr-card">
      <div class="zr-card-title">
        待处理台账
        <div style="margin-left:auto;display:flex;gap:8px">
          <el-button size="small" @click="exportExcel"><el-icon><Download /></el-icon> 导出 Excel</el-button>
          <el-button size="small" type="primary" plain @click="exportPdf"><el-icon><Document /></el-icon> 导出 PDF</el-button>
        </div>
      </div>
      <el-table :data="list.records || []" size="small" stripe v-loading="loading">
        <el-table-column prop="anomalyNo" label="异常编号" width="150" />
        <el-table-column prop="skuCode" label="商品编码" width="130" />
        <el-table-column prop="name" label="商品名称" show-overflow-tooltip />
        <el-table-column prop="category" label="分类" width="100" />
        <el-table-column label="异常类型" width="100">
          <template #default="{ row }">{{ typeText(row.anomalyType) }}</template>
        </el-table-column>
        <el-table-column label="等级" width="80">
          <template #default="{ row }">
            <el-tag :type="row.severity === 'HIGH' ? 'danger' : row.severity === 'MEDIUM' ? 'warning' : 'info'" size="small">{{ row.severity }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="failReason" label="失败原因" show-overflow-tooltip />
        <el-table-column prop="createTime" label="产生时间" width="155" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }"><el-button link type="primary" @click="drawer.open(row.id)">处理</el-button></template>
        </el-table-column>
      </el-table>
      <div style="margin-top:14px;display:flex;justify-content:flex-end">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="list.total || 0"
          v-model:current-page="q.current" v-model:page-size="q.size" :page-sizes="[10,20,50]" @change="load" />
      </div>
    </div>

    <AnomalyDetailDrawer ref="drawer" @updated="load" />
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { api } from '../api'
import AnomalyDetailDrawer from '../components/AnomalyDetailDrawer.vue'

const q = reactive({ current: 1, size: 10, keyword: '', anomalyType: '', status: '', severity: '', category: '', startDate: '', endDate: '' })
const dateRange = ref([])
const list = ref({})
const loading = ref(false)
const drawer = ref()

onMounted(load)
async function load() {
  loading.value = true
  try { list.value = await api.anomalyList(q) } finally { loading.value = false }
}
function onDate(v) { q.startDate = v ? v[0] : ''; q.endDate = v ? v[1] : '' }
function reset() {
  Object.assign(q, { current: 1, keyword: '', anomalyType: '', status: '', severity: '', startDate: '', endDate: '' })
  dateRange.value = []
  load()
}
function exportExcel() { api.download('/anomaly/export-excel', q, '采购异常台账.xlsx') }
function exportPdf() { api.download('/anomaly/export-pdf', q, '采购异常汇总报告.pdf') }
const statusText = s => ({ PENDING: '待处理', PROCESSING: '处理中', RESOLVED: '已解决', IGNORED: '已忽略' }[s] || s)
const statusType = s => ({ PENDING: 'warning', PROCESSING: 'primary', RESOLVED: 'success', IGNORED: 'info' }[s] || 'info')
const typeText = t => ({ CREATE_FAILED: '新增失败', UPDATE_FAILED: '修改失败', DELETE_FAILED: '删除失败' }[t] || t)
</script>

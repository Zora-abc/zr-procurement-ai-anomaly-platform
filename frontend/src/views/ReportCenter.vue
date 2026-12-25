<template>
  <div class="zr-page">
    <div class="zr-card">
      <div class="zr-card-title">异常报表导出</div>
      <el-alert type="info" :closable="false" show-icon
        title="按当前筛选条件导出异常台账 Excel 或月度异常汇总 PDF（含中文字体、KPI 概览与明细）。"
        style="margin-bottom:16px" />
      <el-form :model="q" inline size="small">
        <el-form-item>
          <el-select v-model="q.status" placeholder="状态" clearable style="width:130px">
            <el-option label="待处理" value="PENDING" />
            <el-option label="处理中" value="PROCESSING" />
            <el-option label="已解决" value="RESOLVED" />
            <el-option label="已忽略" value="IGNORED" />
          </el-select>
        </el-form-item>
        <el-form-item><el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" @change="onDate" style="width:230px" /></el-form-item>
        <el-form-item>
          <el-button type="primary" @click="exportExcel">导出 Excel</el-button>
          <el-button type="success" @click="exportPdf">导出 PDF</el-button>
        </el-form-item>
      </el-form>
    </div>
    <div class="zr-card">
      <div class="zr-card-title">报表说明</div>
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="Excel">EasyExcel 流式导出，含编号/编码/名称/类型/等级/状态/失败原因/处理备注</el-descriptions-item>
        <el-descriptions-item label="PDF">iText 8 生成，内嵌中文字体，含汇总概览与明细表</el-descriptions-item>
        <el-descriptions-item label="AI 查询留痕">nl_query_log 表记录每次提问、生成 SQL、是否确认、拦截原因与耗时</el-descriptions-item>
      </el-descriptions>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { api } from '../api'
const q = reactive({ status: '', startDate: '', endDate: '' })
const dateRange = ref([])
function onDate(v) { q.startDate = v ? v[0] : ''; q.endDate = v ? v[1] : '' }
function exportExcel() { api.download('/anomaly/export-excel', q, '采购异常台账.xlsx') }
function exportPdf() { api.download('/anomaly/export-pdf', q, '采购异常汇总报告.pdf') }
</script>

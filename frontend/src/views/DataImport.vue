<template>
  <div class="zr-page">
    <div class="zr-card">
      <div class="zr-card-title">上传商品后台导出文件</div>
      <el-alert type="info" :closable="false" show-icon
        title="支持 .xlsx / .xls / .csv，自动流式解析入库；成功操作同步商品主表，失败操作自动生成异常台账（幂等去重）。"
        style="margin-bottom:16px" />
      <div class="zr-upload-row">
        <el-upload drag :auto-upload="false" :limit="1" accept=".xlsx,.xls,.csv"
          :on-change="onChange" :file-list="fileList" style="flex:1">
          <el-icon class="el-icon--upload"><upload-filled /></el-icon>
          <div class="el-upload__text">将文件拖到此处，或 <em>点击选择文件</em></div>
          <template #tip><div class="el-upload__tip">单次最大 20MB · 请先下载标准模板</div></template>
        </el-upload>
        <div class="zr-upload-actions">
          <el-button @click="downloadTemplate"><el-icon><Download /></el-icon> 下载导入模板</el-button>
          <el-button type="primary" :loading="loading" @click="doUpload" :disabled="!file">
            <el-icon><Upload /></el-icon> 开始解析入库
          </el-button>
        </div>
      </div>
    </div>

    <div v-if="result" class="zr-card">
      <div class="zr-card-title">导入回执 · {{ result.batchNo }}</div>
      <el-row :gutter="12">
        <el-col :span="4"><el-statistic title="总行数" :value="result.totalRows" /></el-col>
        <el-col :span="4"><el-statistic title="入库成功" :value="result.successRows" style="color:#16A34A" /></el-col>
        <el-col :span="4"><el-statistic title="校验失败" :value="result.failRows" style="color:#DC2626" /></el-col>
        <el-col :span="4"><el-statistic title="幂等跳过" :value="result.skipRows" /></el-col>
        <el-col :span="4"><el-statistic title="生成异常" :value="result.anomalyCount" style="color:#EA580C" /></el-col>
        <el-col :span="4" style="display:flex;align-items:center;justify-content:flex-end">
          <el-button v-if="result.errorFileName" type="warning" plain size="small" @click="downloadErrors">
            下载错误明细
          </el-button>
        </el-col>
      </el-row>
      <el-table v-if="result.errors && result.errors.length" :data="result.errors" size="small" stripe style="margin-top:14px">
        <el-table-column prop="rowNo" label="行号" width="80" />
        <el-table-column prop="skuCode" label="商品编码" width="160" />
        <el-table-column prop="errorReason" label="错误原因" />
      </el-table>
    </div>

    <div class="zr-card">
      <div class="zr-card-title">导入批次历史</div>
      <el-table :data="batches" size="small" stripe>
        <el-table-column prop="batchNo" label="批次号" width="200" />
        <el-table-column prop="fileName" label="文件名" show-overflow-tooltip />
        <el-table-column prop="totalRows" label="总行数" width="80" />
        <el-table-column prop="successRows" label="成功" width="70" />
        <el-table-column prop="failRows" label="失败" width="70" />
        <el-table-column prop="operator" label="操作人" width="90" />
        <el-table-column prop="createTime" label="导入时间" width="160" />
        <el-table-column label="错误明细" width="110">
          <template #default="{ row }">
            <el-link v-if="row.errorFile" type="warning" @click="api.download('/import/error-file/' + row.errorFile, {}, row.errorFile)">下载</el-link>
            <span v-else class="zr-muted">-</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../api'
import { ElMessage } from 'element-plus'

const file = ref(null)
const fileList = ref([])
const loading = ref(false)
const result = ref(null)
const batches = ref([])

onMounted(loadBatches)
async function loadBatches() { batches.value = await api.importBatches() }
function onChange(f) { file.value = f.raw; fileList.value = [f] }
async function downloadTemplate() {
  await api.download('/import/template', {}, '采购商品操作明细_导入模板.xlsx')
}
async function doUpload() {
  if (!file.value) return
  const fd = new FormData()
  fd.append('file', file.value)
  loading.value = true
  try {
    result.value = await api.importUpload(fd)
    ElMessage.success('解析入库完成，异常 ' + result.value.anomalyCount + ' 条')
    await loadBatches()
  } finally { loading.value = false }
}
async function downloadErrors() {
  await api.download('/import/error-file/' + result.value.errorFileName, {}, result.value.errorFileName)
}
</script>

<style scoped>
.zr-upload-row { display: flex; gap: 20px; align-items: center; }
.zr-upload-actions { display: flex; flex-direction: column; gap: 12px; width: 200px; }
</style>

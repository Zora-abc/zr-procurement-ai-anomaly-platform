<template>
  <el-drawer v-model="visible" title="异常详情与处理" size="520px">
    <div v-if="detail.record">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="异常编号">{{ detail.record.anomalyNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusType(detail.record.status)" size="small">{{ statusText(detail.record.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="商品编码">{{ detail.record.skuCode }}</el-descriptions-item>
        <el-descriptions-item label="商品名称">{{ detail.record.name }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ detail.record.category }}</el-descriptions-item>
        <el-descriptions-item label="异常类型">{{ typeText(detail.record.anomalyType) }}</el-descriptions-item>
        <el-descriptions-item label="等级">
          <el-tag :type="detail.record.severity === 'HIGH' ? 'danger' : detail.record.severity === 'MEDIUM' ? 'warning' : 'info'" size="small">
            {{ detail.record.severity }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="处理人">{{ detail.record.handler || '-' }}</el-descriptions-item>
        <el-descriptions-item label="失败原因" :span="2">{{ detail.record.failReason }}</el-descriptions-item>
        <el-descriptions-item label="处理备注" :span="2">{{ detail.record.handleNote || '-' }}</el-descriptions-item>
      </el-descriptions>

      <div class="zr-section-title">状态流转</div>
      <el-form :model="form" label-width="70px" size="small">
        <el-form-item label="目标状态">
          <el-select v-model="form.toStatus" placeholder="请选择">
            <el-option v-for="s in nextStatuses" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="处理备注">
          <el-input v-model="form.note" type="textarea" :rows="3" placeholder="请填写处理说明（必填）" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" :disabled="!form.toStatus || !form.note" @click="submit">提交流转</el-button>
        </el-form-item>
      </el-form>

      <div class="zr-section-title">流转时间轴</div>
      <el-timeline>
        <el-timeline-item v-for="l in detail.timeline || []" :key="l.id" :timestamp="l.createTime" placement="top">
          {{ statusText(l.fromStatus) || '创建' }} → {{ statusText(l.toStatus) }}（{{ l.operator }}）
          <div class="zr-muted" style="font-size:12px">{{ l.note }}</div>
        </el-timeline-item>
      </el-timeline>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, computed } from 'vue'
import { api } from '../api'
import { ElMessage } from 'element-plus'

const visible = ref(false)
const detail = ref({})
const saving = ref(false)
const form = ref({ toStatus: '', note: '' })
const ALL = [
  { value: 'PROCESSING', label: '处理中' },
  { value: 'RESOLVED', label: '已解决' },
  { value: 'IGNORED', label: '已忽略' }
]
const nextStatuses = computed(() => {
  const s = detail.value.record?.status
  if (s === 'PENDING') return ALL
  if (s === 'PROCESSING') return ALL.filter(x => x.value !== 'PROCESSING')
  return []
})
const statusText = s => ({ PENDING: '待处理', PROCESSING: '处理中', RESOLVED: '已解决', IGNORED: '已忽略' }[s] || s || '')
const statusType = s => ({ PENDING: 'warning', PROCESSING: 'primary', RESOLVED: 'success', IGNORED: 'info' }[s] || 'info')
const typeText = t => ({ CREATE_FAILED: '新增失败', UPDATE_FAILED: '修改失败', DELETE_FAILED: '删除失败' }[t] || t)
const emit = defineEmits(['updated'])

async function open(id) {
  form.value = { toStatus: '', note: '' }
  detail.value = await api.anomalyDetail(id)
  visible.value = true
}
async function submit() {
  saving.value = true
  try {
    await api.anomalyTransition(detail.value.record.id, form.value)
    ElMessage.success('状态流转成功')
    visible.value = false
    emit('updated')
  } finally { saving.value = false }
}
defineExpose({ open })
</script>

<style scoped>
.zr-section-title { font-size:14px; font-weight:600; margin:20px 0 12px; }
</style>

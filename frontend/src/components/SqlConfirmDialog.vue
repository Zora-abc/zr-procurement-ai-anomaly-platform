<template>
  <el-dialog v-model="visible" title="SQL 执行前人工确认" width="680px" :close-on-click-modal="false">
    <el-alert type="success" :closable="false" show-icon style="margin-bottom:14px"
      title="安全护栏已通过 · AI 仅生成只读 SELECT，不会执行删除或修改" />
    <div class="zr-meta">
      <el-tag size="small" effect="plain">风险等级：{{ preview.riskLevel }}</el-tag>
      <el-tag size="small" type="info" effect="plain">图表：{{ preview.chartType }}</el-tag>
      <span class="zr-muted">预计预览 {{ preview.previewCount }} 行</span>
    </div>
    <div class="zr-label">AI 生成的 SQL</div>
    <div class="zr-sql-code">{{ preview.sql }}</div>
    <div class="zr-label" style="margin-top:12px">结果预览（前 {{ (preview.previewRows || []).length }} 行）</div>
    <el-table :data="preview.previewRows || []" size="small" stripe max-height="220" border>
      <el-table-column v-for="c in preview.columns || []" :key="c" :prop="c" :label="c" show-overflow-tooltip />
    </el-table>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="loading" @click="$emit('confirm')">确认执行查询</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
const visible = defineModel('visible')
defineProps({ preview: { type: Object, default: () => ({}) }, loading: Boolean })
defineEmits(['confirm'])
</script>

<style scoped>
.zr-meta { display: flex; gap: 8px; align-items: center; margin-bottom: 12px; }
.zr-label { font-size: 12px; color: #6b7280; margin-bottom: 6px; }
</style>

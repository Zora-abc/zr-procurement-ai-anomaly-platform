<template>
  <div class="zr-page">
    <div class="zr-card">
      <div class="zr-card-title">AI 模型配置</div>
      <el-alert type="info" :closable="false" show-icon
        title="模型提供方由后端配置文件指定，支持 deepseek / qwen / ollama，密钥通过环境变量注入。"
        style="margin-bottom:16px" />
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="deepseek">https://api.deepseek.com/v1 · deepseek-chat（环境变量 DEEPSEEK_API_KEY）</el-descriptions-item>
        <el-descriptions-item label="qwen">https://dashscope.aliyuncs.com/compatible-mode/v1 · qwen-plus（环境变量 QWEN_API_KEY）</el-descriptions-item>
        <el-descriptions-item label="ollama">http://localhost:11434/v1 · qwen2.5-coder:7b（本地私有化部署）</el-descriptions-item>
      </el-descriptions>
    </div>
    <div class="zr-card">
      <div class="zr-card-title">AI 可用表结构元数据（schema_meta）</div>
      <el-table :data="metas" size="small" stripe max-height="420">
        <el-table-column prop="tableName" label="表名" width="150" />
        <el-table-column prop="columnName" label="字段" width="150" />
        <el-table-column prop="dataType" label="类型" width="100" />
        <el-table-column prop="comment" label="中文注释" />
        <el-table-column prop="enumValues" label="枚举值" show-overflow-tooltip />
        <el-table-column prop="sampleValue" label="示例" width="140" />
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../api'
const metas = ref([])
onMounted(async () => { metas.value = await api.schemaMeta() })
</script>

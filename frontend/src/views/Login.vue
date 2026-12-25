<template>
  <div class="zr-login">
    <div class="zr-login-left">
      <div class="zr-brand"><span class="zr-brand-mark"><el-icon><DataAnalysis /></el-icon></span> 采购商品数据智能分析与异常跟进平台</div>
      <h1>让数据说话，<br/>让异常可控。</h1>
      <p>上传 Excel / CSV 自动解析入库，自然语言问数生成只读 SQL 与图表，异常自动归类、人工跟进闭环。</p>
      <ul class="zr-feats">
        <li>Text-to-SQL 五重只读安全护栏</li>
        <li>新增 / 修改 / 删除失败自动建台账</li>
        <li>结果预览 + 人工确认，AI 不执行写操作</li>
      </ul>
    </div>
    <div class="zr-login-right">
      <div class="zr-login-box">
        <h2>登录</h2>
        <p class="zr-muted">请使用管理员分配的账号登录</p>
        <el-form :model="form" @keyup.enter="submit">
          <el-form-item><el-input v-model="form.username" placeholder="请输入用户名" size="large" prefix-icon="User" /></el-form-item>
          <el-form-item><el-input v-model="form.password" type="password" placeholder="请输入密码" size="large" prefix-icon="Lock" show-password /></el-form-item>
          <el-button type="primary" size="large" style="width:100%" :loading="loading" @click="submit">登 录</el-button>
        </el-form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { useZrStore } from '../store'
import { ElMessage } from 'element-plus'

const form = ref({ username: '', password: '' })
const loading = ref(false)
const router = useRouter()
const store = useZrStore()
async function submit() {
  loading.value = true
  try {
    const res = await api.login(form.value)
    store.setLogin(res.token, res.username)
    ElMessage.success('欢迎，' + res.displayName)
    router.push('/dashboard')
  } finally { loading.value = false }
}
</script>

<style scoped>
.zr-login { display: flex; height: 100vh; }
.zr-login-left { flex: 1; background: #eff4ff; padding: 64px 72px; display: flex; flex-direction: column; justify-content: center; }
.zr-brand { display: flex; align-items: center; gap: 10px; font-size: 14px; color: #1d4ed8; font-weight: 600; margin-bottom: 48px; }
.zr-brand-mark { width: 30px; height: 30px; border-radius: 8px; background: #2563EB; color: #fff; display: flex; align-items: center; justify-content: center; }
.zr-login-left h1 { font-size: 40px; line-height: 1.3; margin: 0 0 20px; color: #111827; font-weight: 600; }
.zr-login-left p { color: #4b5563; font-size: 15px; line-height: 1.8; max-width: 460px; }
.zr-feats { margin-top: 28px; padding-left: 20px; color: #374151; line-height: 2.2; font-size: 14px; }
.zr-login-right { width: 440px; background: #fff; display: flex; align-items: center; justify-content: center; }
.zr-login-box { width: 300px; }
.zr-login-box h2 { font-size: 22px; margin: 0 0 6px; }
.zr-tip { text-align: center; color: #6b7280; font-size: 12px; margin-top: 16px; }
</style>

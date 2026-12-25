<template>
  <el-container class="zr-layout">
    <el-aside width="210px" class="zr-aside">
      <div class="zr-logo">
        <div class="zr-logo-mark"><el-icon><DataAnalysis /></el-icon></div>
        <div>
          <div class="zr-logo-title">采购智能分析</div>
          <div class="zr-logo-sub">异常跟进平台</div>
        </div>
      </div>
      <el-menu :default-active="$route.path" router class="zr-menu" background-color="#ffffff" text-color="#374151" active-text-color="#2563EB">
        <el-menu-item index="/dashboard"><el-icon><DataAnalysis /></el-icon><span>工作台</span></el-menu-item>
        <el-menu-item index="/import"><el-icon><UploadFilled /></el-icon><span>数据导入</span></el-menu-item>
        <el-menu-item index="/ai-query"><el-icon><ChatDotRound /></el-icon><span>AI 智能问数</span></el-menu-item>
        <el-menu-item index="/anomalies"><el-icon><WarningFilled /></el-icon><span>异常台账</span></el-menu-item>
        <el-menu-item index="/reports"><el-icon><Document /></el-icon><span>报表中心</span></el-menu-item>
        <el-menu-item index="/settings"><el-icon><Setting /></el-icon><span>系统设置</span></el-menu-item>
      </el-menu>
      <div class="zr-aside-foot">采购商品数据智能分析与异常跟进平台</div>
    </el-aside>
    <el-container>
      <el-header class="zr-header">
        <div class="zr-crumb">{{ $route.meta.title || '工作台' }}</div>
        <div class="zr-header-right">
          <el-tag type="info" size="small" effect="plain">只读 SQL 护栏已启用</el-tag>
          <el-dropdown @command="onCommand">
            <span class="zr-user"><el-icon><User /></el-icon> {{ store.username || '管理员' }} <el-icon><ArrowDown /></el-icon></span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main class="zr-main"><router-view /></el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useZrStore } from '../store'
const store = useZrStore()
const router = useRouter()
function onCommand(cmd) {
  if (cmd === 'logout') { store.logout(); router.push('/login') }
}
</script>

<style scoped>
.zr-layout { height: 100vh; }
.zr-aside { background: #fff; border-right: 1px solid #e5e7eb; display: flex; flex-direction: column; }
.zr-logo { display: flex; align-items: center; gap: 10px; padding: 18px 16px; border-bottom: 1px solid #f0f1f4; }
.zr-logo-mark { width: 36px; height: 36px; border-radius: 9px; background: #2563EB; color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 15px; }
.zr-logo-title { font-size: 14px; font-weight: 600; }
.zr-logo-sub { font-size: 11px; color: #6b7280; margin-top: 2px; }
.zr-menu { border-right: none; flex: 1; padding-top: 8px; }
.zr-aside-foot { padding: 14px 16px; font-size: 11px; color: #9ca3af; border-top: 1px solid #f0f1f4; }
.zr-header { background: #fff; border-bottom: 1px solid #e5e7eb; display: flex; align-items: center; justify-content: space-between; padding: 0 20px; height: 56px; }
.zr-crumb { font-size: 15px; font-weight: 600; }
.zr-header-right { display: flex; align-items: center; gap: 14px; }
.zr-user { cursor: pointer; display: flex; align-items: center; gap: 6px; font-size: 13px; }
.zr-main { background: #f5f7fa; overflow-y: auto; }
</style>

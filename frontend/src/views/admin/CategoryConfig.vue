<template>
  <div class="page-container">
    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      style="margin-bottom: 16px"
    />

    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>物料类别同步配置</span>
          <el-tag size="small" effect="plain">已配置 {{ list.length }} 类</el-tag>
        </div>
      </template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 18px"
        title="说明"
        description="系统只同步下方已配置类别下的 ERP 物料。新增类别保存后会自动拉取该类别全部物料；ERP 后续新增了新类别的物料，在这里新增该类别即可。删除类别不会删除已同步进来的物料。"
      />

      <!-- 已配置类别列表 -->
      <el-table :data="list" v-loading="loading" size="small" border style="width: 100%">
        <el-table-column prop="categoryId" label="类别代码" min-width="120" />
        <el-table-column prop="categoryName" label="类别名称" min-width="140" />
        <el-table-column label="上次更新" min-width="160">
          <template #default="{ row }">
            <span class="meta-text">{{ formatDateTime(row.updatedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :loading="syncingId === row.id" @click="handleSync(row)">重新同步</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && list.length === 0" description="尚未配置物料类别，请在下方新增" :image-size="60" />

      <!-- 新增类别 -->
      <div class="add-panel">
        <div class="add-title">新增物料类别</div>
        <el-form :model="form" label-width="110px" @submit.prevent>
          <el-form-item label="物料类别代码" required>
            <el-input
              v-model="form.categoryId"
              placeholder="ERP 物料类别代码，如 10090600（对应 MaterialCategoryId）"
              clearable
              style="max-width: 420px"
            />
            <div class="field-tip">同步时按 MaterialCategoryId = '类别代码' 过滤 ERP 物料；已存在的类别会被更新</div>
          </el-form-item>
          <el-form-item label="物料类别名称">
            <el-input
              v-model="form.categoryName"
              placeholder="ERP 物料类别名称，如 激光丝杠（对应 MaterialCategoryName）"
              clearable
              style="max-width: 420px"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="handleAdd">保存并同步</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-alert
        v-if="lastSyncMsg"
        :title="lastSyncMsg"
        :type="lastSyncOk ? 'success' : 'error'"
        show-icon
        :closable="false"
        style="margin-top: 12px"
      />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getCategoryConfig, saveCategoryConfig, syncCategoryConfig, deleteCategoryConfig
} from '@/api/material'

const loading = ref(false)
const saving = ref(false)
const syncingId = ref(null)
const error = ref('')
const list = ref([])
const form = reactive({ categoryId: '', categoryName: '' })
const lastSyncMsg = ref('')
const lastSyncOk = ref(true)

function formatDateTime(value) {
  if (!value) return '-'
  const num = Number(value)
  const date = isNaN(num) ? new Date(value) : new Date(num)
  if (isNaN(date.getTime())) return '-'
  const pad = n => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

async function fetchList() {
  loading.value = true
  error.value = ''
  try {
    const res = await getCategoryConfig()
    list.value = Array.isArray(res.data) ? res.data : []
  } catch (err) {
    error.value = '加载配置失败'
    console.error(err)
  } finally {
    loading.value = false
  }
}

async function handleAdd() {
  if (!form.categoryId || !form.categoryId.trim()) {
    ElMessage.warning('请填写物料类别代码')
    return
  }
  saving.value = true
  lastSyncMsg.value = ''
  try {
    const res = await saveCategoryConfig({
      categoryId: form.categoryId.trim(),
      categoryName: (form.categoryName || '').trim()
    })
    lastSyncOk.value = true
    lastSyncMsg.value = res.msg || '类别已保存并同步完成'
    ElMessage.success('保存成功')
    form.categoryId = ''
    form.categoryName = ''
    await fetchList()
  } catch (err) {
    lastSyncOk.value = false
    lastSyncMsg.value = err.response?.data?.msg || '保存或同步失败'
    ElMessage.error(lastSyncMsg.value)
  } finally {
    saving.value = false
  }
}

async function handleSync(row) {
  syncingId.value = row.id
  lastSyncMsg.value = ''
  try {
    const res = await syncCategoryConfig(row.id)
    lastSyncOk.value = true
    lastSyncMsg.value = `${row.categoryId} ${row.categoryName || ''}：${res.msg || '同步完成'}`
    ElMessage.success('同步完成')
  } catch (err) {
    lastSyncOk.value = false
    lastSyncMsg.value = err.response?.data?.msg || '同步失败'
    ElMessage.error(lastSyncMsg.value)
  } finally {
    syncingId.value = null
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除类别「${row.categoryId} ${row.categoryName || ''}」的配置？已同步进来的物料不会被删除。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteCategoryConfig(row.id)
    ElMessage.success('已删除')
    await fetchList()
  } catch (err) {
    ElMessage.error(err.response?.data?.msg || '删除失败')
  }
}

onMounted(fetchList)
</script>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  gap: 8px;
}
.field-tip {
  font-size: 12px;
  color: #909399;
  line-height: 1.4;
  margin-top: 2px;
}
.meta-text {
  font-size: 12px;
  color: #909399;
}
.add-panel {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px solid #ebeef5;
}
.add-title {
  font-size: 13px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 14px;
}
</style>

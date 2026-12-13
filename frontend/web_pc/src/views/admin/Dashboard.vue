<template>
  <ViewPage class="admin-page">
    <div v-if="visibleStats.length" class="stat-grid">
      <div v-for="item in visibleStats" :key="item.label" class="stat-card panel">
        <el-icon>
          <component :is="item.icon" />
        </el-icon>
        <div>
          <span>{{ item.label }}</span>
          <strong>{{ item.value }}</strong>
        </div>
      </div>
    </div>

    <div v-if="hasDashboardSections" class="dashboard-grid">
      <el-card v-if="canViewApplications" shadow="never">
        <template #header>最新申请</template>
        <el-table :data="applications" height="360">
          <el-table-column label="编号" prop="id" width="80" />
          <el-table-column label="申请人" min-width="120" prop="applicantName" />
          <el-table-column label="社团" min-width="130" prop="clubName" />
          <el-table-column label="状态" prop="status" width="110">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)">{{
                applicationStatusText(row.status)
              }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card v-if="canViewInterviews" shadow="never">
        <template #header>近期面试</template>
        <el-table :data="interviews" height="360">
          <el-table-column label="编号" prop="id" width="80" />
          <el-table-column label="申请编号" min-width="120" prop="applicationId" />
          <el-table-column label="状态" prop="status" width="110">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)">{{ interviewStatusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="时间" min-width="160" prop="scheduledStartAt">
            <template #default="{ row }"
              >{{ formatDateTime(row.scheduledStartAt) }}
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <br />

      <el-card v-if="canManageRegistration" shadow="never" style="grid-column: span 2">
        <div style="display: flex; align-items: center; justify-content: space-between">
          <span>前端用户注册功能</span>
          <el-switch
            :disabled="!settingsReady"
            v-model="registerEnabled"
            :loading="switchLoading"
            active-text="开启注册"
            inactive-text="关闭注册"
            @change="handleRegisterSwitch"
          />
        </div>
      </el-card>

      <el-card v-if="canManageRegistration" shadow="never" style="grid-column: span 2">
        <div style="display: flex; align-items: center; justify-content: space-between">
          <div>
            <span>激活页引导流程</span>
            <p style="margin: 4px 0 0; color: var(--oa-muted); font-size: 12px">
              关闭后，未激活用户将不再被强制跳转到激活页
            </p>
          </div>
          <el-switch
            :disabled="!settingsReady"
            v-model="activationEnabled"
            :loading="activationSwitchLoading"
            active-text="已启用"
            inactive-text="已关闭"
            @change="handleActivationSwitch"
          />
        </div>
      </el-card>
    </div>

    <el-empty v-if="showEmptyState" description="当前账号没有可展示的概览数据权限" />
  </ViewPage>
</template>

<script setup lang="ts">
import ViewPage from '@/components/common/ViewPage.vue'
import { DocumentChecked, OfficeBuilding, User, UserFilled } from '@element-plus/icons-vue'
import { computed, markRaw, onMounted, ref, type Component } from 'vue'
import { authApi, dashboardApi } from '@/api'
import {
  applicationStatusText,
  formatDateTime,
  interviewStatusText,
  statusType,
} from '@/utils/format.ts'
import { hasAnyPermission, hasRole } from '@/utils/permission.ts'
import { ElMessage } from 'element-plus/es/components/message/index'

type DashboardStatKey = 'users' | 'clubs' | 'applications' | 'memberships'

type DashboardStat = {
  key: DashboardStatKey
  label: string
  value: number | string
  icon: Component
  permissions: string[]
}

const switchLoading = ref(false)
const activationSwitchLoading = ref(false)

const applications = ref<any[]>([])

const interviews = ref<any[]>([])

const stats = ref<DashboardStat[]>([
  {
    key: 'users',
    label: '用户总数',
    value: '--',
    icon: markRaw(User),
    permissions: ['user:list'],
  },
  {
    key: 'clubs',
    label: '社团数量',
    value: '--',
    icon: markRaw(OfficeBuilding),
    permissions: ['club:list'],
  },
  {
    key: 'applications',
    label: '申请总数',
    value: '--',
    icon: markRaw(DocumentChecked),
    permissions: ['application:list'],
  },
  {
    key: 'memberships',
    label: '成员总数',
    value: '--',
    icon: markRaw(UserFilled),
    permissions: ['membership:list'],
  },
])

const registerEnabled = ref(false)
const activationEnabled = ref(true)

const visibleStats = computed(() => {
  return stats.value.filter((item) => hasAnyPermission(item.permissions))
})

const canViewApplications = computed(() => {
  return hasAnyPermission(['application:list'])
})

const canViewInterviews = computed(() => {
  return hasAnyPermission(['interview:list'])
})

const canManageRegistration = computed(() => {
  return hasRole('super_admin')
})

const hasDashboardSections = computed(() => {
  return canViewApplications.value || canViewInterviews.value || canManageRegistration.value
})

const showEmptyState = computed(() => {
  return !visibleStats.value.length && !hasDashboardSections.value
})

const settingsReady = ref(false)

async function loadDashboard() {
  if (showEmptyState.value) return
  try {
    const data = await dashboardApi.overview()
    for (const stat of stats.value) stat.value = data.stats[stat.key] ?? '--'
    applications.value = data.recentApplications ?? []
    interviews.value = data.recentInterviews ?? []
    if (typeof data.registerEnabled === 'boolean' && typeof data.activationEnabled === 'boolean') {
      registerEnabled.value = data.registerEnabled
      activationEnabled.value = data.activationEnabled
      settingsReady.value = true
    }
  } catch (error) {
    console.error('加载概览数据失败', error)
  }
}

async function handleRegisterSwitch(value: any) {
  switchLoading.value = true
  try {
    await authApi.updateRegisterEnabled(value)
    ElMessage.success(value ? '已开启注册' : '已关闭注册')
  } catch (error) {
    // 如果后端更新失败，UI 状态回滚
    registerEnabled.value = !value
    ElMessage.error('操作失败')
  } finally {
    switchLoading.value = false
  }
}

async function handleActivationSwitch(value: any) {
  activationSwitchLoading.value = true
  try {
    await authApi.updateActivationEnabled(value)
    ElMessage.success(value ? '已启用激活页' : '已关闭激活页')
  } catch (error) {
    activationEnabled.value = !value
    ElMessage.error('操作失败')
  } finally {
    activationSwitchLoading.value = false
  }
}

onMounted(loadDashboard)
</script>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  overflow: hidden;
  margin-bottom: 0;
  border: 1px solid var(--oa-border);
  border-radius: var(--oa-radius);
  background: var(--oa-border);
}

.stat-card {
  display: flex;
  min-height: 152px;
  align-items: center;
  gap: 14px;
  padding: 24px;
  border: 0;
  border-radius: 0;
  background: var(--oa-elevated-bg);
  animation: oaFadeUp 0.42s ease both;
}

.stat-card .el-icon {
  color: var(--oa-primary);
  font-size: 30px;
}

.stat-card span {
  display: block;
  color: var(--oa-muted);
}

.stat-card strong {
  display: block;
  margin-top: 4px;
  font-family: var(--font-family-display);
  font-size: var(--oa-font-size-display);
  font-weight: 600;
  line-height: 1.1;
}

.dashboard-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--oa-border);
  border-radius: var(--oa-radius);
  background: var(--oa-border);
}

.dashboard-grid > br {
  display: none;
}

.dashboard-grid :deep(.el-card) {
  border: 0 !important;
  border-radius: 0 !important;
}

@media (max-width: 1050px) {
  .stat-grid,
  .dashboard-grid {
    grid-template-columns: 1fr;
  }
}
</style>

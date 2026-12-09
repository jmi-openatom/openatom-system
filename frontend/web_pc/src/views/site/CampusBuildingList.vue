<template>
  <main class="campus-list">
    <router-link class="campus-list__back" to="/campus-map">
      <ArrowLeft :size="16" aria-hidden="true" />校园地图
    </router-link>
    <header class="campus-list__header">
      <h1>校园楼宇列表</h1>
      <p>查阅楼宇介绍和实拍图，也可以免登录上传。</p>
    </header>

    <nav class="campus-list__nav" aria-label="楼宇列表导航">
      <router-link
        :to="{ name: 'site-campus-list' }"
        :aria-current="!showSubmissions ? 'page' : undefined"
      >
        楼宇资料
      </router-link>
      <router-link
        :to="{ name: 'site-campus-list', query: { view: 'submissions' } }"
        :aria-current="showSubmissions ? 'page' : undefined"
      >
        投稿记录
      </router-link>
      <router-link
        :to="{
          name: 'site-campus-activity-upload',
          query: expandedId ? { building: expandedId } : {},
        }"
      >
        活动上传
      </router-link>
    </nav>

    <section v-if="showSubmissions" class="campus-list__records" aria-label="投稿记录">
      <CampusBuildingSubmissions v-if="canReadSubmissions" embedded />
      <template v-else>
        <p>投稿记录包含姓名、学号和手机号，仅有查看权限的账号可访问。</p>
        <el-button v-if="!loggedIn" tag="router-link" :to="loginLink" type="primary">
          登录查看
        </el-button>
      </template>
    </section>
    <section v-else aria-label="楼宇资料">
      <label class="campus-list__search">
        <Search :size="17" aria-hidden="true" />
        <input v-model.trim="query" type="search" placeholder="搜索楼宇" aria-label="搜索楼宇" />
      </label>
      <ul v-if="buildings.length" class="campus-list__buildings">
        <li v-for="building in buildings" :key="building.id">
          <div class="campus-list__row">
            <button
              type="button"
              class="campus-list__name"
              :aria-expanded="expandedId === String(building.id)"
              @click="toggleDetail(building.id)"
            >
              <ChevronDown
                :size="16"
                aria-hidden="true"
                :class="{ 'campus-list__chevron--expanded': expandedId === String(building.id) }"
              />
              {{ building.name }}
            </button>
            <div class="campus-list__actions">
              <router-link
                class="campus-list__map-link"
                :to="{ name: 'site-campus-map', query: { building: String(building.id) } }"
                :aria-label="`在地图查看${building.name}`"
              >
                <MapPin :size="15" aria-hidden="true" />地图
              </router-link>
              <el-button :aria-label="`上传${building.name}资料`" @click="openUpload(building)">
                <Upload :size="15" aria-hidden="true" />上传
              </el-button>
            </div>
          </div>
          <div v-if="expandedId === String(building.id)" class="campus-list__detail">
            <CampusBuildingCard :building="building" inline />
          </div>
        </li>
      </ul>
      <p v-else class="campus-list__empty" role="status">没有找到匹配的楼宇。</p>
    </section>

    <CampusBuildingSubmissionDialog
      v-if="uploadBuilding"
      :key="uploadBuilding.id"
      v-model="uploadOpen"
      :building="uploadBuilding"
    />
  </main>
</template>

<script setup lang="ts">
import { computed, defineAsyncComponent, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, ChevronDown, MapPin, Search, Upload } from 'lucide-vue-next'
import CampusBuildingCard from '@/components/site/home/CampusBuildingCard.vue'
import CampusBuildingSubmissionDialog from '@/components/site/home/CampusBuildingSubmissionDialog.vue'
import { CAMPUS_BUILDINGS } from '@/components/site/home/campusLabels'
import { getToken } from '@/utils/auth'
import { hasAnyPermission } from '@/utils/permission'

const CampusBuildingSubmissions = defineAsyncComponent(
  () => import('@/views/admin/CampusBuildings.vue'),
)
const route = useRoute()
const query = ref('')
const showSubmissions = computed(() => route.query.view === 'submissions')
const loggedIn = Boolean(getToken())
const canReadSubmissions = hasAnyPermission(['campus-building:list'])
const loginLink = { path: '/login', query: { redirect: '/list?view=submissions' } }
const expandedId = ref(typeof route.query.building === 'string' ? route.query.building : '')
const buildings = computed(() =>
  CAMPUS_BUILDINGS.filter((building) => building.name.includes(query.value)),
)
const uploadOpen = ref(false)
const uploadBuilding = ref<(typeof CAMPUS_BUILDINGS)[number]>()

function toggleDetail(id: string | number) {
  expandedId.value = expandedId.value === String(id) ? '' : String(id)
}

function openUpload(building: (typeof CAMPUS_BUILDINGS)[number]) {
  uploadBuilding.value = building
  uploadOpen.value = true
}
</script>

<style scoped>
.campus-list {
  max-width: 1160px;
  min-height: 100svh;
  margin: 0 auto;
  padding: clamp(24px, 5vw, 64px) clamp(16px, 4vw, 48px);
  color: var(--oa-text);
}
.campus-list__back,
.campus-list__map-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--oa-muted);
  text-decoration: none;
}
.campus-list__back:hover,
.campus-list__map-link:hover {
  color: var(--oa-text);
  text-decoration: underline;
}
.campus-list__header {
  margin: 24px 0;
}
.campus-list__header h1 {
  margin: 0;
  font-size: clamp(28px, 5vw, 40px);
  font-weight: 650;
}
.campus-list__header p,
.campus-list__empty,
.campus-list__records > p {
  margin: 8px 0 0;
  color: var(--oa-muted);
  font-size: 14px;
}
.campus-list__nav {
  display: flex;
  gap: 20px;
  margin-bottom: 18px;
  border-bottom: 1px solid var(--oa-border);
}
.campus-list__nav a {
  padding: 8px 2px 10px;
  border-bottom: 2px solid transparent;
  color: var(--oa-muted);
  text-decoration: none;
}
.campus-list__nav a[aria-current='page'] {
  border-color: var(--el-color-primary);
  color: var(--oa-text);
  font-weight: 600;
}
.campus-list__search {
  display: flex;
  align-items: center;
  gap: 8px;
  width: min(360px, 100%);
  padding: 0 12px;
  border: 1px solid var(--oa-border);
  border-radius: 8px;
  color: var(--oa-muted);
  background: var(--oa-surface);
}
.campus-list__search:focus-within {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}
.campus-list__search input {
  width: 100%;
  min-width: 0;
  padding: 9px 0;
  border: 0;
  outline: 0;
  color: var(--oa-text);
  background: transparent;
}
.campus-list__buildings {
  margin: 16px 0 0;
  padding: 0;
  border: 1px solid var(--oa-border);
  border-radius: 12px;
  background: var(--oa-surface);
  list-style: none;
}
.campus-list__buildings li + li {
  border-top: 1px solid var(--oa-border);
}
.campus-list__row,
.campus-list__actions,
.campus-list__name {
  display: flex;
  align-items: center;
  gap: 8px;
}
.campus-list__row {
  justify-content: space-between;
  min-height: 56px;
  padding: 8px 14px;
}
.campus-list__name {
  flex: 1;
  width: 100%;
  min-height: 36px;
  padding: 0;
  border: 0;
  color: var(--oa-text);
  background: transparent;
  text-align: left;
  cursor: pointer;
}
.campus-list__name svg {
  flex-shrink: 0;
  color: var(--oa-muted);
}
.campus-list__chevron--expanded {
  transform: rotate(180deg);
}
.campus-list__actions {
  flex-shrink: 0;
}
.campus-list__actions .el-button svg {
  margin-right: 4px;
}
.campus-list__map-link {
  padding: 7px 5px;
  font-size: 13px;
}
.campus-list__detail {
  padding: 8px 14px 0;
}
.campus-list__records > .el-button {
  margin-top: 12px;
}
</style>

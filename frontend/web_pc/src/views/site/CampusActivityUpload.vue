<template>
  <main class="campus-upload">
    <router-link :to="{ name: 'site-campus-map', query: mapQuery }" class="campus-upload__back">
      <ArrowLeft :size="16" aria-hidden="true" />校园地图
    </router-link>

    <section class="campus-upload__panel" aria-labelledby="campus-upload-title">
      <h1 id="campus-upload-title">校园地图活动上传</h1>
      <p>选择楼宇，填写本人的学号、姓名和手机号后提交资料。提交成功后会显示上传凭证。</p>

      <form class="campus-upload__form" @submit.prevent="submissionOpen = Boolean(building)">
        <label for="campus-upload-building">选择楼宇</label>
        <el-select
          id="campus-upload-building"
          v-model="buildingId"
          filterable
          placeholder="搜索或选择楼宇"
        >
          <el-option
            v-for="item in CAMPUS_BUILDINGS"
            :key="item.id"
            :label="item.name"
            :value="String(item.id)"
          />
        </el-select>
        <el-button type="primary" native-type="submit" :disabled="!building">
          填写资料并上传
        </el-button>
      </form>
    </section>

    <CampusBuildingSubmissionDialog
      v-if="building"
      :key="building.id"
      v-model="submissionOpen"
      :building="building"
    />
  </main>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft } from 'lucide-vue-next'
import CampusBuildingSubmissionDialog from '@/components/site/home/CampusBuildingSubmissionDialog.vue'
import { CAMPUS_BUILDINGS } from '@/components/site/home/campusLabels'

const route = useRoute()
const initialBuilding = CAMPUS_BUILDINGS.find((item) => String(item.id) === route.query.building)
const buildingId = ref(initialBuilding ? String(initialBuilding.id) : '')
const building = computed(() =>
  CAMPUS_BUILDINGS.find((item) => String(item.id) === buildingId.value),
)
const mapQuery = computed(() => (buildingId.value ? { building: buildingId.value } : {}))
const submissionOpen = ref(false)
</script>

<style scoped>
.campus-upload {
  width: min(100%, 700px);
  margin: 0 auto;
  padding: clamp(24px, 6vw, 72px) clamp(16px, 4vw, 40px);
  color: var(--oa-text);
}
.campus-upload__back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--oa-muted);
  text-decoration: none;
}
.campus-upload__back:hover {
  color: var(--oa-text);
  text-decoration: underline;
}
.campus-upload__panel {
  margin-top: 20px;
  padding: clamp(20px, 5vw, 34px);
  border: 1px solid var(--oa-border);
  border-radius: 14px;
  background: var(--oa-surface);
}
.campus-upload__panel h1 {
  margin: 0;
  font-size: clamp(24px, 5vw, 32px);
}
.campus-upload__panel p {
  margin: 10px 0 20px;
  color: var(--oa-muted);
  font-size: 14px;
  line-height: 1.7;
}
.campus-upload__form {
  display: grid;
  gap: 8px;
}
.campus-upload__form label {
  font-size: 14px;
  font-weight: 600;
}
.campus-upload__form .el-button {
  justify-self: start;
  margin-top: 8px;
}
</style>

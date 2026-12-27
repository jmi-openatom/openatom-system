<template>
  <section
    id="community"
    aria-labelledby="community-title"
    class="story-community story-section home-interactive-section"
  >
    <div class="story-container">
      <header class="story-section-head">
        <div>
          <h2 id="community-title">每一个数字背后，<br />都是一起走过的路。</h2>
        </div>
        <span class="story-community__annotation">连接 · 分享 · 生长</span>
      </header>
      <div :aria-busy="loading">
        <el-skeleton v-if="loading" :rows="3" aria-label="正在加载社团统计数据" />
        <dl ref="list" v-else-if="metrics.length" class="community-metrics">
          <div v-for="metric in metrics" :key="metric.label">
            <dt>{{ metric.label }}</dt>
            <dd :aria-label="String(metric.value)">{{ displayValue(metric.value) }}</dd>
            <p>{{ metric.note }}</p>
          </div>
        </dl>
        <p v-else class="story-empty">暂无社团统计数据</p>
      </div>
    </div>
  </section>
</template>
<script lang="ts" setup>
import { computed, ref, watch } from 'vue'
import {
  useElementVisibility,
  usePreferredReducedMotion,
  useTransition,
  TransitionPresets,
} from '@vueuse/core'

const list = ref<HTMLElement>()
const visible = useElementVisibility(list)
const motion = usePreferredReducedMotion()
const target = ref(0)
const progress = useTransition(target, {
  duration: 1150,
  transition: TransitionPresets.easeOutQuart,
  disabled: computed(() => motion.value === 'reduce'),
})
watch(visible, (inView) => {
  if (inView) target.value = 1
})

function displayValue(value: string | number) {
  const text = String(value)
  if (progress.value >= 1 || motion.value === 'reduce') return text
  return text.replace(/^(\d+)(?=\+?$|[人项次个篇])/, (digits) =>
    String(Math.round(Number(digits) * progress.value)),
  )
}

withDefaults(defineProps<{ metrics: any[]; techStack: string[]; loading?: boolean }>(), {
  loading: false,
})
</script>

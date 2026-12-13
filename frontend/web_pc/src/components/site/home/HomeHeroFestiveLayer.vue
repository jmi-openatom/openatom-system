<template>
  <div
    ref="layer"
    class="festive-layer"
    :data-tone="tone"
    :data-atmosphere="atmosphere"
    :data-playing="playing"
    aria-hidden="true"
  >
    <div
      v-for="id in particles"
      :key="id"
      class="festive-particles"
      :class="`festive-particles--${id}`"
    >
      <span v-for="(style, index) in particleStyles" :key="index" :style="style"></span>
    </div>

    <div
      v-for="{ id, corner } in positioned"
      :key="id"
      class="festive-ornament"
      :class="`festive-ornament--${id}`"
      :data-corner="corner"
    >
      <template v-if="illustrations[id]">
        <img
          :src="illustrations[id]"
          class="festive-art festive-illustration"
          alt=""
          decoding="async"
          draggable="false"
          @error="hideIllustration"
        />
      </template>
      <div v-else-if="id === 'stars'" class="festive-art stars">
        <span></span><span></span><span></span>
      </div>
      <div v-else-if="id === 'lights'" class="festive-art lights">
        <span v-for="bulb in 5" :key="bulb"></span>
      </div>
      <div v-else-if="id === 'cloud'" class="festive-art cloud"></div>
      <div v-else-if="id === 'osmanthus'" class="festive-art blossoms">
        <span v-for="flower in 5" :key="flower"></span>
      </div>
      <div v-else-if="id === 'waves'" class="festive-art waves">
        <span v-for="line in 3" :key="line"></span>
      </div>
      <div v-else-if="id === 'code-1024'" class="festive-art code-mark">1024</div>
      <div v-else-if="id === 'terminal'" class="festive-art terminal"><span>&gt;_</span></div>
      <div v-else-if="id === 'branches'" class="festive-art branches">
        <span
          v-for="node in 4"
          :key="node"
          class="branches__node"
          :style="{ '--node-delay': (node - 1) * 0.45 + 's' }"
        ></span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import type { FestivalTheme } from '@/api/homeHeroFestivals'

const props = defineProps<{
  theme: FestivalTheme
  tone: 'light' | 'dark'
  reduceMotion?: boolean
}>()

type Corner = 'top-start' | 'top-end' | 'bottom-start' | 'bottom-end'
const corners: Corner[] = ['bottom-start', 'top-end', 'top-start', 'bottom-end']
const illustrations: Record<string, string> = {
  tree: '/hero-festivals/winter-foreground.webp',
  lantern: '/hero-festivals/lantern.webp',
  'lantern-pair': '/hero-festivals/lantern.webp',
  'flower-lantern': '/hero-festivals/flower-lantern.webp',
  moon: '/hero-festivals/moon.webp',
  zongzi: '/hero-festivals/zongzi.webp',
  ribbon: '/hero-festivals/ribbon.webp',
}

function hideIllustration(event: Event) {
  if (event.currentTarget instanceof HTMLImageElement) event.currentTarget.hidden = true
}

const preferredCorners: Record<string, Corner> = {
  tree: 'bottom-start',
  lantern: 'top-end',
  'lantern-pair': 'top-start',
  'flower-lantern': 'bottom-start',
  moon: 'top-end',
  zongzi: 'bottom-start',
  ribbon: 'bottom-start',
  stars: 'top-end',
  lights: 'top-start',
  cloud: 'bottom-start',
  osmanthus: 'bottom-end',
  waves: 'bottom-end',
  'code-1024': 'bottom-start',
  terminal: 'top-start',
  branches: 'top-end',
}

const particles = computed(() =>
  props.theme.ornamentIds.filter((id) => id === 'snow' || id === 'confetti'),
)
const atmosphere = computed(() => {
  const ids = props.theme.ornamentIds
  if (ids.includes('tree') || ids.includes('snow')) return 'winter'
  if (ids.includes('moon')) return 'moon'
  if (ids.includes('code-1024') || ids.includes('terminal') || ids.includes('branches'))
    return 'code'
  if (ids.includes('lantern') || ids.includes('flower-lantern') || ids.includes('ribbon'))
    return 'warm'
  return undefined
})
const positioned = computed(() => {
  const assigned = new Set<Corner>()
  const ids = [...props.theme.ornamentIds]
  const treeIndex = ids.indexOf('tree')
  if (treeIndex > 0) ids.unshift(...ids.splice(treeIndex, 1))
  if (ids.includes('lantern') && ids.length < 3) ids.push('lantern-pair')
  return ids.flatMap((id) => {
    if (!Object.hasOwn(preferredCorners, id)) return []
    const preferred = preferredCorners[id]
    if (!preferred) return []
    const corner = assigned.has(preferred) ? corners.find((item) => !assigned.has(item)) : preferred
    if (!corner) return []
    assigned.add(corner)
    return [{ id, corner }]
  })
})

const particleStyles = Array.from({ length: 26 }, (_, index) => {
  const edge = 2 + ((index * 7) % 20)
  return {
    '--x': (index % 2 === 0 ? edge : 100 - edge) + '%',
    '--y': 9 + ((index * 17) % 81) + '%',
    '--size': 2 + ((index * 13) % 7) + 'px',
    '--fall-delay': (index % 6) * 0.17 + 's',
    '--drift': 12 + (index % 5) * 7 + 'px',
    '--confetti': ['#d2993d', '#d75846', '#4aa89a'][index % 3],
  }
})

const layer = ref<HTMLElement>()
const playing = ref(false)
let visible = false
let played = false
let observer: IntersectionObserver | undefined
let preference: MediaQueryList | undefined
let timer: number | undefined

function stop() {
  window.clearTimeout(timer)
  playing.value = false
}

function syncPlayback() {
  if (!visible || document.hidden || preference?.matches || props.reduceMotion) {
    stop()
  } else if (!played && props.theme.motion === 'light') {
    played = true
    playing.value = true
    timer = window.setTimeout(stop, 4800)
  }
}

onMounted(() => {
  if (
    !layer.value ||
    !('IntersectionObserver' in window) ||
    !window.CSS?.supports('animation-name', 'none')
  )
    return
  preference = window.matchMedia('(prefers-reduced-motion: reduce)')
  observer = new IntersectionObserver(([entry]) => {
    visible = entry?.isIntersecting === true
    syncPlayback()
  })
  observer.observe(layer.value)
  preference.addEventListener('change', syncPlayback)
  document.addEventListener('visibilitychange', syncPlayback)
})

onUnmounted(() => {
  observer?.disconnect()
  preference?.removeEventListener('change', syncPlayback)
  document.removeEventListener('visibilitychange', syncPlayback)
  stop()
})
</script>

<style scoped src="./home-hero-festivals.css"></style>

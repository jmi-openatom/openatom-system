import { onMounted, onUnmounted, shallowRef } from 'vue'
import { homeHeroFestivalsApi, type FestivalTheme } from '@/api/homeHeroFestivals'

export function useHomeHeroFestival() {
  const theme = shallowRef<FestivalTheme | null>(null)
  let timer: number | undefined
  let pending: AbortController | undefined
  let signature = ''

  async function refresh() {
    window.clearTimeout(timer)
    pending?.abort()
    pending = undefined
    if (document.hidden) return

    const controller = new AbortController()
    pending = controller
    const started = performance.now()
    let delay = 45_000
    try {
      const data = await homeHeroFestivalsApi.publicState(controller.signal)
      if (controller.signal.aborted) return
      const value = data?.theme
      const next =
        value &&
        Array.isArray(value.ornamentIds) &&
        value.ornamentIds.length > 0 &&
        value.ornamentIds.length <= 3 &&
        value.ornamentIds.every((id) => typeof id === 'string') &&
        (value.motion === 'light' || value.motion === 'static')
          ? value
          : null
      const nextSignature = next
        ? JSON.stringify([next.motion, next.ornamentIds, next.greeting])
        : ''
      if (signature !== nextSignature) {
        signature = nextSignature
        theme.value = next
      }

      if (data?.nextChangeAt) {
        const ms = Date.parse(data.nextChangeAt) - Date.parse(data.serverTime)
        if (Number.isFinite(ms))
          delay = Math.min(delay, Math.max(150, ms - (performance.now() - started)))
      }
    } catch {
      if (controller.signal.aborted) return
      signature = ''
      theme.value = null
    } finally {
      if (!controller.signal.aborted) {
        pending = undefined
        timer = window.setTimeout(refresh, delay)
      }
    }
  }

  onMounted(() => {
    timer = window.setTimeout(refresh, 0)
    document.addEventListener('visibilitychange', refresh)
    window.addEventListener('online', refresh)
  })

  onUnmounted(() => {
    window.clearTimeout(timer)
    pending?.abort()
    document.removeEventListener('visibilitychange', refresh)
    window.removeEventListener('online', refresh)
  })

  return theme
}

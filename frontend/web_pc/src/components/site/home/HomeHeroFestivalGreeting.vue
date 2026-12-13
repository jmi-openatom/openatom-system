<template>
  <p v-if="message" class="festival-greeting">{{ message }}</p>
</template>

<script setup lang="ts">
defineProps<{ message?: string }>()
</script>

<style scoped>
.festival-greeting {
  position: absolute;
  inset: calc(100% + 18px) 0 auto;
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 11px;
  width: min(88%, 600px);
  margin: 0 auto;
  color: var(--festival-greeting-color, #685339);
  font-size: clamp(13px, 1.15vw, 16px);
  font-weight: 600;
  line-height: 1.6;
  text-align: center;
  text-wrap: balance;
}

.festival-greeting::before,
.festival-greeting::after {
  flex: 0 0 clamp(10px, 2vw, 24px);
  height: 1px;
  background: currentColor;
  opacity: 0.45;
  content: '';
}

html.dark .festival-greeting {
  color: var(--festival-greeting-color, #f1d4a9);
}

@media (max-height: 480px) {
  .festival-greeting {
    inset-block-start: calc(100% + 8px);
  }
}
</style>

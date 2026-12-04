<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useData, withBase } from 'vitepress'
import Icon from './Icon.vue'
import Island from './Island.vue'
import { DISCORD, GITHUB, useNav, type NavLink } from './site'
import { useRelease } from './release'

// The bar at the top. On a wide screen the links are the outlined chips of the app, with a filled chip that slides to the open page. On a phone the links move to the island at the bottom.
const props = defineProps<{ home: boolean }>()
const { isDark } = useData()
const { links, isActive, path } = useNav()
const { recommended, seen } = useRelease()

const scrolled = ref(false)
const menu = ref<HTMLElement>()
const pill = ref({ x: 0, w: 0, shown: false })
const hovered = ref<NavLink | null>(null)

// The filled chip sits under the hovered link, or under the open page when nothing is hovered.
function place() {
  const target = hovered.value ?? links.value.find(isActive)
  const el = target && menu.value?.querySelector<HTMLElement>(`[data-link="${target.link}"]`)
  pill.value = el ? { x: el.offsetLeft, w: el.offsetWidth, shown: true } : { ...pill.value, shown: false }
}
const onScroll = () => (scrolled.value = window.scrollY > 8)

onMounted(() => {
  onScroll()
  window.addEventListener('scroll', onScroll, { passive: true })
  document.fonts?.ready.then(place)
  place()
})
onUnmounted(() => window.removeEventListener('scroll', onScroll))
watch([path, hovered], () => nextTick(place))

// The button at the right goes straight to the file for the device the visitor is on, when there is one.
const getHref = computed(() => {
  const device = seen.value
  const entry = device !== 'other' && device !== 'server' ? recommended(device) : undefined
  return entry?.asset.browser_download_url ?? withBase('/download')
})
const toggleTheme = () => (isDark.value = !isDark.value)
</script>

<template>
  <header class="bar" :class="{ solid: scrolled || !props.home }">
    <div class="inner">
      <a class="brand" :href="withBase('/')" aria-label="Sumizuri home">
        <img :src="withBase('/logo.png')" alt="" width="32" height="32" />
        <span>Sumizuri</span>
      </a>

      <nav ref="menu" class="chips" aria-label="Main" @mouseleave="hovered = null">
        <span class="pill" :class="{ shown: pill.shown }" :style="{ transform: `translateX(${pill.x}px)`, width: `${pill.w}px` }" />
        <a
          v-for="link in links"
          :key="link.link"
          :data-link="link.link"
          :href="withBase(link.link)"
          :class="{ active: isActive(link) }"
          :aria-current="isActive(link) ? 'page' : undefined"
          @mouseenter="hovered = link"
          @focus="hovered = link"
          @blur="hovered = null"
          >{{ link.text }}</a
        >
      </nav>

      <div class="tools">
        <button class="icon" type="button" :aria-label="isDark ? 'Use the light look' : 'Use the dark look'" @click="toggleTheme">
          <Icon :name="isDark ? 'sun' : 'moon'" />
        </button>
        <a class="icon wide-only" :href="DISCORD" target="_blank" rel="noopener" aria-label="Discord"><Icon name="discord" /></a>
        <a class="icon wide-only" :href="GITHUB" target="_blank" rel="noopener" aria-label="GitHub"><Icon name="github" /></a>
        <a class="get" :href="getHref">Get the app</a>
      </div>
    </div>
  </header>
  <Island />
</template>

<style scoped>
.bar {
  position: fixed;
  inset: 0 0 auto;
  z-index: 50;
  transition:
    background 0.3s var(--sz-ease),
    box-shadow 0.3s var(--sz-ease);
}
.bar.solid {
  background: var(--sz-bar);
  box-shadow: 0 1px 0 var(--sz-line);
  -webkit-backdrop-filter: saturate(1.3) blur(18px);
  backdrop-filter: saturate(1.3) blur(18px);
}
.inner {
  display: flex;
  align-items: center;
  gap: 16px;
  max-width: 1360px;
  height: var(--sz-bar-h);
  margin: 0 auto;
  padding: 0 var(--sz-gutter);
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1 1 0;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: -0.015em;
  text-decoration: none;
}
.brand img {
  width: 32px;
  height: 32px;
  border-radius: 10px;
}

.chips {
  position: relative;
  display: flex;
  gap: 8px;
}
.chips a {
  position: relative;
  z-index: 1;
  padding: 8px 18px;
  border-radius: 999px;
  border: 1px solid var(--sz-line-2);
  font-size: 14.5px;
  font-weight: 500;
  color: var(--sz-text-2);
  text-decoration: none;
  transition:
    color 0.2s,
    border-color 0.2s;
}
.chips a:hover,
.chips a.active {
  color: var(--sz-text);
}
.chips a.active {
  border-color: transparent;
}
.pill {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  border-radius: 999px;
  background: var(--sz-high);
  opacity: 0;
  transition:
    transform 0.35s var(--sz-ease),
    width 0.35s var(--sz-ease),
    opacity 0.2s;
}
.pill.shown {
  opacity: 1;
}

.tools {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 4px;
  flex: 1 1 0;
}
.icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--sz-text-2);
  cursor: pointer;
  transition:
    background 0.2s,
    color 0.2s;
}
.icon:hover {
  background: var(--sz-surface-2);
  color: var(--sz-text);
}
.icon svg {
  width: 20px;
  height: 20px;
}
.get {
  margin-left: 8px;
  padding: 10px 18px;
  border-radius: 999px;
  background: var(--sz-accent);
  color: var(--sz-on-accent);
  font-size: 14.5px;
  font-weight: 650;
  text-decoration: none;
  white-space: nowrap;
  transition: background 0.2s;
}
.get:hover {
  background: var(--sz-accent-hover);
}

@media (max-width: 860px) {
  .chips,
  .wide-only {
    display: none;
  }
  .get {
    padding: 9px 15px;
    font-size: 14px;
  }
}
</style>

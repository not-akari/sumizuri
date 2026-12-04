<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { useData, withBase } from 'vitepress'
import Glyph from './Glyph.vue'
import GroupList, { type Group } from './GroupList.vue'
import Icon from './Icon.vue'
import { DISCORD, GITHUB, useNav, type SideGroup, type SideItem } from './site'

// The floating bar of the app at the bottom of a phone screen: Home, Guides, Download, and More, which opens a sheet with every other page.
const { links, isActive, path } = useNav()
const { theme } = useData()
// The guide list is in the sheet on every page, so the guides are one tap away from anywhere.
const groups = computed<SideGroup[]>(() =>
  ((theme.value.sidebar?.['/guides'] ?? []) as (SideItem | SideGroup)[]).map((entry) =>
    'items' in entry ? entry : { text: '', items: [entry] },
  ),
)
const open = ref(false)

const guides = computed(() => links.value.find((link) => link.link === '/guides'))
const download = computed(() => links.value.find((link) => link.link === '/download'))
const others = computed(() => links.value.filter((link) => link !== guides.value && link !== download.value))

const sheet = computed<Group[]>(() => [
  {
    rows: [
      ...others.value.map((link) => ({ title: link.text, icon: link.icon, link: link.link, active: isActive(link) })),
      { title: 'Terms', icon: 'scale', link: '/terms', active: path.value === '/terms' },
    ],
  },
  ...groups.value
    .filter((group) => group.text)
    .map((group) => ({
      label: group.text,
      rows: group.items.map((item) => ({ title: item.text, icon: item.icon, link: item.link, active: item.link === path.value })),
    })),
])

const moreActive = computed(() => others.value.some(isActive) || path.value === '/terms')
watch(path, () => (open.value = false))
watch(open, (value) => document.documentElement.classList.toggle('sz-locked', value))
onUnmounted(() => document.documentElement.classList.remove('sz-locked'))
</script>

<template>
  <div class="island-wrap">
    <Transition name="fade">
      <div v-if="open" class="scrim" @click="open = false" />
    </Transition>
    <Transition name="sheet">
      <div v-if="open" class="sheet" role="dialog" aria-label="More pages">
        <span class="grab" aria-hidden="true" />
        <GroupList :groups="sheet" />
        <div class="social">
          <a :href="DISCORD" target="_blank" rel="noopener"><Icon name="discord" /> Discord</a>
          <a :href="GITHUB" target="_blank" rel="noopener"><Icon name="github" /> GitHub</a>
        </div>
      </div>
    </Transition>

    <nav class="island" aria-label="Main">
      <a :href="withBase('/')" :class="{ active: path === '/' && !open }" aria-label="Home"><Glyph name="home" /></a>
      <a v-if="guides" :href="withBase(guides.link)" :class="{ active: isActive(guides) && !open }" aria-label="Guides"><Glyph name="book" /></a>
      <a v-if="download" :href="withBase(download.link)" :class="{ active: isActive(download) && !open }" aria-label="Download"><Glyph name="download" /></a>
      <button type="button" :class="{ active: open || moreActive }" :aria-expanded="open" aria-label="More pages" @click="open = !open">
        <Icon v-if="open" name="close" />
        <Glyph v-else name="more" />
      </button>
    </nav>
  </div>
</template>

<style scoped>
.island-wrap {
  display: none;
}
@media (max-width: 860px) {
  .island-wrap {
    display: block;
  }
}
.island {
  position: fixed;
  left: 50%;
  bottom: calc(16px + env(safe-area-inset-bottom));
  z-index: 60;
  display: flex;
  gap: 4px;
  padding: 7px;
  border-radius: 999px;
  background: var(--sz-island);
  box-shadow: var(--sz-shadow), 0 0 0 1px var(--sz-line);
  -webkit-backdrop-filter: blur(20px);
  backdrop-filter: blur(20px);
  transform: translateX(-50%);
}
.island a,
.island button {
  display: grid;
  place-items: center;
  width: 58px;
  height: 46px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--sz-text-2);
  cursor: pointer;
  transition:
    background 0.25s var(--sz-ease),
    color 0.2s;
}
.island .active {
  background: var(--sz-high);
  color: var(--sz-text);
}
.island svg {
  width: 23px;
  height: 23px;
  transition: transform 0.25s var(--sz-ease);
}

.scrim {
  position: fixed;
  inset: 0;
  z-index: 55;
  background: rgba(0, 0, 0, 0.45);
}
.sheet {
  position: fixed;
  left: 8px;
  right: 8px;
  bottom: 8px;
  z-index: 58;
  max-height: calc(100dvh - 80px);
  overflow-y: auto;
  padding: 10px 14px calc(96px + env(safe-area-inset-bottom));
  border-radius: 28px;
  background: var(--sz-bg);
  box-shadow: 0 0 0 1px var(--sz-line), 0 -20px 60px -20px rgba(0, 0, 0, 0.6);
}
.grab {
  display: block;
  width: 40px;
  height: 4px;
  margin: 4px auto 16px;
  border-radius: 4px;
  background: var(--sz-line-2);
}
.social {
  display: flex;
  gap: 10px;
  margin-top: 22px;
}
.social a {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  border-radius: 999px;
  border: 1px solid var(--sz-line-2);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
}
.social svg {
  width: 17px;
  height: 17px;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.25s;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
.sheet-enter-active,
.sheet-leave-active {
  transition:
    transform 0.35s var(--sz-ease),
    opacity 0.25s;
}
.sheet-enter-from,
.sheet-leave-to {
  transform: translateY(40px);
  opacity: 0;
}
</style>

<style>
html.sz-locked {
  overflow: hidden;
}
</style>

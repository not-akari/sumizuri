<script setup lang="ts">
import { computed } from 'vue'
import { useData } from 'vitepress'
import DocPage from './DocPage.vue'
import InkWash from './InkWash.vue'
import NotFound from './NotFound.vue'
import SiteFooter from './SiteFooter.vue'
import TopBar from './TopBar.vue'

// The frame of every page: the top bar, the page itself, and the footer.
const { frontmatter, page } = useData()
const home = computed(() => frontmatter.value.layout === 'home')
</script>

<template>
  <div class="shell" :class="{ home }">
    <InkWash />
    <a class="skip" href="#main">Skip to the page</a>
    <TopBar :home="home" />
    <main id="main" class="main">
      <NotFound v-if="page.isNotFound" />
      <Content v-else-if="home" />
      <DocPage v-else />
    </main>
    <SiteFooter />
  </div>
</template>

<style scoped>
.shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}
.main {
  flex: 1;
  padding-top: var(--sz-bar-h);
}
.skip {
  position: fixed;
  top: 10px;
  left: 10px;
  z-index: 100;
  padding: 10px 16px;
  border-radius: 999px;
  background: var(--sz-accent);
  color: var(--sz-on-accent);
  font-weight: 600;
  text-decoration: none;
  transform: translateY(-200%);
}
.skip:focus {
  transform: none;
}
</style>

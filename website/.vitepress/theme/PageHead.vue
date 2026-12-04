<script setup lang="ts">
import { useData } from 'vitepress'

// The top of an inner page, like the top of a screen in the app: a small label, a large title, one line about the page, and a few short facts as chips.
const { frontmatter, page } = useData()
</script>

<template>
  <header class="page-head">
    <p class="label">{{ frontmatter.eyebrow ?? 'Sumizuri' }}</p>
    <h1>{{ frontmatter.heading ?? frontmatter.title ?? page.title }}</h1>
    <p v-if="frontmatter.lead" class="lead">{{ frontmatter.lead }}</p>
    <ul v-if="frontmatter.facts" class="facts">
      <li v-for="fact in frontmatter.facts" :key="fact">{{ fact }}</li>
    </ul>
  </header>
</template>

<style scoped>
.page-head {
  margin: 0 0 44px;
}
.label {
  margin: 0 0 14px;
  font-size: 13px;
  font-weight: 650;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--sz-text-3);
}
h1 {
  margin: 0;
  font-size: clamp(34px, 5vw, 50px);
  line-height: 1.06;
  letter-spacing: -0.035em;
  font-weight: 700;
  text-wrap: balance;
}
.lead {
  margin: 14px 0 0;
  max-width: 34em;
  font-size: clamp(17px, 2vw, 19px);
  line-height: 1.6;
  color: var(--sz-text-2);
  text-wrap: pretty;
}
.facts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 22px 0 0;
  padding: 0;
  list-style: none;
}
.facts li {
  padding: 7px 15px;
  border-radius: 999px;
  border: 1px solid var(--sz-line-2);
  color: var(--sz-text-2);
  font-size: 14px;
  font-weight: 500;
}
</style>

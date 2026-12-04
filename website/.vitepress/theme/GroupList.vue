<script setup lang="ts">
import { withBase } from 'vitepress'
import Glyph from './Glyph.vue'

// Rows grouped on cards, the way the settings of the app look: a label over each card, and on each row an icon, a title, a line under it and an arrow.
export type Row = { title: string; text?: string; icon?: string; link: string; active?: boolean }
export type Group = { label?: string; rows: Row[] }
defineProps<{ groups: Group[]; dense?: boolean }>()

const outside = (link: string) => /^https?:/.test(link)
const href = (link: string) => (outside(link) ? link : withBase(link))
</script>

<template>
  <div class="groups raw" :class="{ dense }">
    <section v-for="(group, index) in groups" :key="group.label ?? index" class="group">
      <p v-if="group.label" class="label">{{ group.label }}</p>
      <div class="card">
        <a
          v-for="row in group.rows"
          :key="row.link + row.title"
          class="row"
          :class="{ active: row.active }"
          :href="href(row.link)"
          :target="outside(row.link) ? '_blank' : undefined"
          :rel="outside(row.link) ? 'noopener' : undefined"
          :aria-current="row.active ? 'page' : undefined"
        >
          <Glyph v-if="row.icon" :name="row.icon" class="icon" />
          <span class="words">
            <span class="title">{{ row.title }}</span>
            <span v-if="row.text" class="text">{{ row.text }}</span>
          </span>
          <Glyph name="chevron" class="chev" />
        </a>
      </div>
    </section>
  </div>
</template>

<style scoped>
.groups {
  display: grid;
  gap: 26px;
}
.label {
  margin: 0 0 10px 6px;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--sz-text-2);
}
.card {
  overflow: hidden;
  border-radius: 20px;
  border: 1px solid var(--sz-line);
  background: color-mix(in srgb, var(--sz-surface) 88%, transparent);
}
.row {
  position: relative;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 18px;
  padding: 16px 20px;
  color: var(--sz-text);
  text-decoration: none;
  transition: background 0.2s;
}
.row + .row::before {
  content: '';
  position: absolute;
  top: 0;
  left: 20px;
  right: 20px;
  height: 1px;
  background: var(--sz-line);
}
.row:hover {
  background: var(--sz-surface-2);
}
.row.active {
  background: var(--sz-accent-soft);
}
.row.active .title,
.row.active .icon {
  color: var(--sz-accent);
}
.icon {
  width: 24px;
  height: 24px;
  color: var(--sz-text-2);
}
.words {
  display: grid;
  gap: 2px;
  min-width: 0;
}
.title {
  font-size: 16.5px;
  font-weight: 500;
  letter-spacing: 0.005em;
}
.text {
  display: -webkit-box;
  overflow: hidden;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  font-size: 14px;
  color: var(--sz-text-2);
}
.chev {
  width: 18px;
  height: 18px;
  color: var(--sz-text-3);
  transition: transform 0.2s var(--sz-ease);
}
.row:hover .chev {
  transform: translateX(2px);
}

.dense {
  gap: 20px;
}
.dense .label {
  font-size: 13px;
  margin-bottom: 8px;
}
.dense .card {
  border-radius: 16px;
}
.dense .row {
  gap: 12px;
  padding: 10px 14px;
}
.dense .row + .row::before {
  left: 14px;
  right: 14px;
}
.dense .icon {
  width: 19px;
  height: 19px;
}
.dense .title {
  font-size: 14.5px;
}
.dense .chev {
  display: none;
}
</style>

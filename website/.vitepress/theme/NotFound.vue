<script setup lang="ts">
import { withBase } from 'vitepress'
</script>

<!-- The page for an address the site does not have. -->
<template>
  <section class="missing">
    <span class="seal" aria-hidden="true">墨</span>
    <h1>This page is not here</h1>
    <p>It may have moved, or the address has a typo.</p>
    <div class="actions">
      <a class="sz-button primary" :href="withBase('/')">Go home</a>
      <a class="sz-button" :href="withBase('/guides')">See the guides</a>
    </div>
  </section>
</template>

<style scoped>
.missing {
  display: grid;
  justify-items: center;
  gap: 14px;
  max-width: 560px;
  margin: 0 auto;
  padding: 120px var(--sz-gutter);
  text-align: center;
}
.seal {
  font-family: var(--sz-jp);
  display: grid;
  place-items: center;
  width: 64px;
  height: 64px;
  border-radius: 18px;
  background: var(--sz-accent);
  color: var(--sz-on-accent);
  font-size: 32px;
  font-weight: 700;
}
h1 {
  margin: 12px 0 0;
  font-size: clamp(30px, 5vw, 44px);
  letter-spacing: -0.03em;
}
p {
  margin: 0;
  color: var(--sz-text-2);
}
.actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 14px;
}
</style>

<script setup lang="ts">
import { withBase } from 'vitepress'

// The reader of the app, drawn live inside a phone on the home page: a page of Pepper&Carrot by David Revoy, with the see-through controls over it.
</script>

<template>
  <div class="reader" role="img" aria-label="The reader of the app, with a page of a comic and the controls over it">
    <img class="page" :src="withBase('/art/pc-11.jpg')" alt="" loading="eager" decoding="async" />
    <div class="top">
      <span class="back">‹</span>
      <div>
        <p class="name">Pepper&amp;Carrot</p>
        <p class="chapter">Episode 11</p>
      </div>
    </div>
    <div class="bottom">
      <div class="slider"><span class="fill" /><span class="knob" /></div>
      <div class="row">
        <span>1 / 6</span>
        <span class="mode">Right to left</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.reader {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  background: #0b0c0e;
  font-family: var(--sz-font);
  color: #e7e7e8;
}
p {
  margin: 0;
}
.page {
  display: block;
  width: 100%;
  height: auto;
}
.top {
  position: absolute;
  top: 7cqw;
  left: 4cqw;
  right: 4cqw;
  display: flex;
  align-items: center;
  gap: 3cqw;
  padding: 2.6cqw 4cqw;
  border-radius: 999px;
  background: rgba(20, 22, 26, 0.72);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
}
.back {
  font-size: 7cqw;
  line-height: 1;
}
.name {
  font-size: 3.6cqw;
  font-weight: 600;
}
.chapter {
  font-size: 3cqw;
  color: #e8e0b0;
}
.bottom {
  position: absolute;
  left: 4cqw;
  right: 4cqw;
  bottom: 5cqw;
  padding: 4cqw 5cqw 3.4cqw;
  border-radius: 6cqw;
  background: rgba(20, 22, 26, 0.72);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
}
.slider {
  position: relative;
  height: 1.2cqw;
  border-radius: 1cqw;
  background: rgba(255, 255, 255, 0.2);
}
.fill {
  position: absolute;
  inset: 0 68% 0 0;
  border-radius: inherit;
  background: #e8e0b0;
}
.knob {
  position: absolute;
  top: 50%;
  left: 32%;
  width: 4cqw;
  height: 4cqw;
  margin: -2cqw 0 0 -2cqw;
  border-radius: 50%;
  background: #e8e0b0;
}
.row {
  display: flex;
  justify-content: space-between;
  margin-top: 3cqw;
  font-size: 3cqw;
  color: #b9bcc2;
}
.mode {
  color: #e8e0b0;
}
</style>

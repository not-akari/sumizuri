<script setup lang="ts">
import { withBase } from 'vitepress'
import Glyph from './Glyph.vue'

// The Library screen of the app, drawn live inside the phone on the home page, with free comics and open movies as the titles. It always shows the dark look, as the app does by default. Sizes follow the width of the screen, so it looks the same at any size.
const books = [
  { title: 'The Witches of Chaosah', img: '/art/cover-11.jpg', star: true },
  { title: 'Sintel', img: '/art/sintel.jpg', badge: '12' },
  { title: 'The Unity Tree', img: '/art/cover-24.jpg', badge: '3' },
  { title: 'The Potion of Flight', img: '/art/cover-01.jpg', star: true, badge: '51' },
  { title: 'Big Buck Bunny', img: '/art/bunny.jpg' },
  { title: 'The Tears of the Phoenix', img: '/art/cover-37.jpg', badge: '8' },
  { title: 'Cosmos Laundromat', img: '/art/cosmos.jpg', badge: '99' },
  { title: 'The Picnic', img: '/art/cover-20.jpg', star: true },
]
</script>

<template>
  <div class="mock" aria-label="The library of the app, with covers on a grid and the floating bar at the bottom" role="img">
    <div class="head">
      <div>
        <p class="title">Library</p>
        <p class="count">96 titles</p>
      </div>
      <div class="icons">
        <svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="6" /><path d="M20 20l-4.5-4.5" /></svg>
        <svg viewBox="0 0 24 24"><path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z" /></svg>
        <svg viewBox="0 0 24 24"><path d="M12 5h.01M12 12h.01M12 19h.01" /></svg>
      </div>
    </div>
    <div class="chips">
      <span class="sort"><Glyph name="sort" />Last read</span>
      <span class="bar" />
      <span class="on">All</span>
      <span>Manga</span>
      <span>Novel</span>
    </div>
    <div class="scroller">
      <div class="grid">
        <div v-for="book in books" :key="book.title" class="book">
          <div class="cover">
            <img :src="withBase(book.img)" alt="" loading="eager" decoding="async" />
            <span v-if="book.star" class="star"><Glyph name="star" /></span>
            <span v-if="book.badge" class="badge">{{ book.badge }}</span>
          </div>
          <p>{{ book.title }}</p>
        </div>
      </div>
    </div>
    <div class="island">
      <span class="on"><Glyph name="shelf" /></span>
      <span class="dot-wrap"><Glyph name="update" /><b>99+</b></span>
      <span><Glyph name="book" /></span>
      <span><Glyph name="globe" /></span>
      <span class="avatar">A</span>
    </div>
  </div>
</template>

<style scoped>
.mock {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  padding: 9cqw 4.5cqw 0;
  background: #0f1114;
  color: #e7e7e8;
  font-family: var(--sz-font);
  text-align: left;
}
p {
  margin: 0;
}
.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}
.title {
  font-size: 7cqw;
  font-weight: 700;
  line-height: 1.1;
}
.count {
  font-size: 3.2cqw;
  color: #8b8c8e;
}
.icons {
  display: flex;
  gap: 5cqw;
  padding-top: 1.5cqw;
}
.icons svg {
  width: 5.2cqw;
  height: 5.2cqw;
  fill: none;
  stroke: #e7e7e8;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.chips {
  display: flex;
  align-items: center;
  gap: 1.8cqw;
  margin-top: 5cqw;
  white-space: nowrap;
}
.chips span {
  display: inline-flex;
  align-items: center;
  gap: 1.4cqw;
  padding: 1.7cqw 3.6cqw;
  border-radius: 999px;
  border: 0.3cqw solid #3a3c3e;
  font-size: 3.3cqw;
  color: #9b9c9d;
}
.chips .sort {
  color: #e7e7e8;
}
.chips .sort svg {
  width: 3.8cqw;
  height: 3.8cqw;
  color: #e8e0b0;
}
.chips .bar {
  width: 0.3cqw;
  height: 6cqw;
  padding: 0;
  border: 0;
  background: #3a3c3e;
}
.chips .on {
  background: #2e3032;
  border-color: transparent;
  color: #e7e7e8;
}
.scroller {
  flex: 1;
  overflow: hidden;
  margin-top: 5cqw;
  -webkit-mask-image: linear-gradient(180deg, #000 85%, transparent);
  mask-image: linear-gradient(180deg, #000 85%, transparent);
}
.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 5cqw 4.4cqw;
  animation: browse 26s ease-in-out 1.2s infinite alternate;
}
@keyframes browse {
  0%,
  12% {
    transform: translateY(0);
  }
  88%,
  100% {
    transform: translateY(-62%);
  }
}
.cover {
  position: relative;
  overflow: hidden;
  aspect-ratio: 3 / 4.3;
  border-radius: 2cqw;
  box-shadow: inset 0 0 0 0.3cqw rgba(255, 255, 255, 0.08);
}
.cover img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center top;
}
.star {
  position: absolute;
  z-index: 1;
  top: 2cqw;
  left: 2cqw;
  display: grid;
  place-items: center;
  width: 5.2cqw;
  height: 5.2cqw;
  border-radius: 50%;
  background: #a9b0cc;
  color: #f4f5fa;
}
.star svg {
  width: 3cqw;
  height: 3cqw;
  fill: currentColor;
  stroke: none;
}
.badge {
  position: absolute;
  z-index: 1;
  top: 2cqw;
  right: 2cqw;
  display: grid;
  place-items: center;
  min-width: 5.6cqw;
  height: 5.6cqw;
  padding: 0 1.2cqw;
  border-radius: 999px;
  background: #0f1114;
  box-shadow: inset 0 0 0 0.35cqw #e8e0b0;
  color: #e8e0b0;
  font-size: 2.6cqw;
  font-weight: 700;
}
.book p {
  margin-top: 1.6cqw;
  font-size: 3.2cqw;
  line-height: 1.3;
}
.island {
  position: absolute;
  left: 50%;
  bottom: 4cqw;
  display: flex;
  gap: 1cqw;
  padding: 1.6cqw;
  border-radius: 999px;
  background: rgba(31, 33, 35, 0.94);
  box-shadow: 0 0 0 0.3cqw #2a2c2f;
  transform: translateX(-50%);
}
.island span {
  position: relative;
  display: grid;
  place-items: center;
  width: 11cqw;
  height: 9cqw;
  border-radius: 999px;
  color: #9b9c9d;
}
.island span.on {
  background: #2e3032;
  color: #e7e7e8;
}
.island svg {
  width: 5cqw;
  height: 5cqw;
}
.island b {
  position: absolute;
  top: -1.4cqw;
  left: 5.4cqw;
  padding: 0.3cqw 1.2cqw;
  border-radius: 999px;
  background: #e8e0b0;
  color: #1c1b15;
  font-size: 2.2cqw;
}
.island .avatar {
  font-size: 3cqw;
  font-weight: 700;
  color: #e7e7e8;
}
@media (prefers-reduced-motion: reduce) {
  .grid {
    animation: none;
  }
}
</style>

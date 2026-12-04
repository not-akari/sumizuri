<!-- The backdrop of the app behind every page: a thin arc across the top left and soft ink hills along the bottom. -->
<template>
  <div class="wash" aria-hidden="true">
    <svg class="arc" viewBox="0 0 1000 1000" preserveAspectRatio="none">
      <circle cx="500" cy="500" r="498" />
    </svg>
    <svg class="hills" viewBox="0 0 1440 420" preserveAspectRatio="none">
      <path d="M0 210 C 220 120, 420 260, 660 190 S 1080 90, 1440 170 V420 H0Z" />
      <path d="M0 290 C 260 220, 520 330, 780 270 S 1200 210, 1440 260 V420 H0Z" />
      <path d="M0 360 C 300 320, 560 390, 860 350 S 1260 320, 1440 345 V420 H0Z" />
    </svg>
  </div>
</template>

<style scoped>
.wash {
  position: fixed;
  inset: 0;
  z-index: -1;
  overflow: hidden;
  pointer-events: none;
}
.arc {
  position: absolute;
  top: -38vmax;
  left: -34vmax;
  width: 110vmax;
  height: 110vmax;
}
.arc circle {
  fill: none;
  stroke: var(--sz-arc);
  stroke-width: 1.6;
  vector-effect: non-scaling-stroke;
}
.hills {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  width: 100%;
  height: 48vh;
}
.hills path {
  fill: var(--sz-hill);
}
</style>

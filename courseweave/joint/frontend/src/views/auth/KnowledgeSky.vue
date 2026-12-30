<template>
  <svg class="knowledge-sky" viewBox="0 82 400 460" fill="none" aria-hidden="true" focusable="false">
    <defs>
      <radialGradient id="sky-light">
        <stop stop-color="#fff3ad" stop-opacity=".5"/>
        <stop offset="1" stop-color="#a0edc0" stop-opacity="0"/>
      </radialGradient>
      <radialGradient id="sky-shadow">
        <stop stop-color="#002e2b" stop-opacity=".7"/>
        <stop offset="1" stop-color="#003735" stop-opacity="0"/>
      </radialGradient>
      <linearGradient id="sky-jade" x2=".3" y2="1">
        <stop stop-color="#d3f7db"/>
        <stop offset="1" stop-color="#66c9af"/>
      </linearGradient>
      <linearGradient id="sky-gold" x2="0" y2="1">
        <stop stop-color="#fffde9"/>
        <stop offset="1" stop-color="#ffce72"/>
      </linearGradient>
      <linearGradient id="sky-leaf">
        <stop stop-color="#fffde6"/>
        <stop offset=".58" stop-color="#f9f7d7"/>
        <stop offset=".91" stop-color="#e1edcd"/>
        <stop offset="1" stop-color="#a8d2b9"/>
      </linearGradient>
      <linearGradient id="sky-binding">
        <stop stop-color="#52c5ac"/>
        <stop offset=".8" stop-color="#218b7f"/>
        <stop offset="1" stop-color="#105950"/>
      </linearGradient>
      <linearGradient id="sky-ribbon" x2=".3" y2="1">
        <stop stop-color="#ffe39b"/>
        <stop offset=".5" stop-color="#f6b451"/>
        <stop offset="1" stop-color="#e68432"/>
      </linearGradient>

      <path id="sky-spark" d="M0-9Q1-1 7 0Q1 1 0 9Q-1 1-7 0Q-1-1 0-9" fill="currentColor"/>
      <g id="sky-station">
        <circle r="33" fill="#7cdabc" fill-opacity=".09" stroke="#a3efce" stroke-opacity=".4"/>
        <circle r="26" fill="url(#sky-jade)" stroke="#eaffda" stroke-width="1.3"/>
      </g>
      <g id="sky-volume">
        <path d="M200 503Q153 466 37 457L67 377L200 411Z" fill="#043c39"/>
        <path d="M200 497Q145 459 32 449L62 369L200 407Z" fill="url(#sky-binding)" stroke="#6dd7b8"/>
        <path d="M200 488Q147 449 42 443L70 373L200 410Z" fill="#79c7ab"/>
        <path d="M200 483Q144 445 45 438L70 371L200 411Z" fill="#c4e8c9"/>
        <path d="M46 435Q147 442 200 481M47 432Q147 438 200 479M49 428Q144 434 200 477" stroke="#529e8b"/>
        <path d="M200 476Q146 433 50 424L75 359Q160 371 200 410Z" fill="url(#sky-jade)" stroke="#dcf6d4"/>
        <path d="M200 476Q151 429 58 416L83 349Q165 366 200 407Z" fill="#d1efcb"/>
      </g>
      <g id="sky-page">
        <path d="M200 476Q146 421 65 407L88 342Q160 348 200 405Z" fill="url(#sky-leaf)" stroke="#f8ffe8"/>
        <path d="M102 359Q145 367 174 392M99 367Q147 376 183 408M96 375Q148 384 181 415M93 383Q143 392 178 421M90 391Q128 398 149 412"
          stroke="#73aa8b" stroke-opacity=".49" stroke-width="1.65" stroke-linecap="round"/>
      </g>
      <path id="sky-stem" pathLength="1" d="M200 408V264"/>
      <path id="sky-code" pathLength="1" d="M200 264Q147 220 91 237"/>
      <path id="sky-data" pathLength="1" d="M200 264Q195 200 184 151"/>
      <path id="sky-chart" pathLength="1" d="M200 264Q262 284 312 228"/>
    </defs>

    <!-- Fine orbits stay behind the three course topics. -->
    <g class="sky-detail" stroke="#9be8cc" stroke-width=".85">
      <circle cx="200" cy="289" r="174" opacity=".17"/>
      <circle cx="200" cy="289" r="149" opacity=".26" stroke-dasharray="2 6"/>
      <ellipse cx="200" cy="268" rx="205" ry="100" transform="rotate(-26 200 268)" opacity=".23"/>
      <path d="M91 237Q88 161 184 151Q273 133 312 228M91 237Q156 317 200 406Q241 307 312 228" opacity=".61"/>
      <path d="M48 278L91 237L134 290L200 264L264 187L312 228L352 272L285 333M137 111L184 151L264 187L306 138" opacity=".43"/>
      <g fill="#96e0c4" stroke="none">
        <circle cx="137" cy="111" r="2.8"/><circle cx="48" cy="278" r="3"/>
        <circle cx="134" cy="290" r="3.5"/><circle cx="352" cy="272" r="3.5"/>
        <circle cx="306" cy="138" r="3"/><circle cx="285" cy="333" r="2.5"/>
        <circle cx="67" cy="135" r="1.6"/><circle cx="140" cy="188" r="1.7"/>
        <circle cx="371" cy="210" r="1.4"/><circle cx="230" cy="126" r="1.5"/>
      </g>
      <g fill="#ffd278" stroke="#84d7b1" stroke-opacity=".42">
        <circle cx="264" cy="187" r="4"/><circle cx="264" cy="187" r="8" fill="none"/>
        <circle cx="67" cy="335" r="3"/><circle cx="328" cy="153" r="2.5"/>
      </g>
    </g>

    <g stroke-linecap="round" stroke-width="1.6">
      <g v-for="(branch, index) in ['stem','code','data','chart']" :key="branch"
        :style="{ '--start': [260, 840, 1020, 1200][index] + 'ms' }">
        <use class="sky-line" :href="'#sky-' + branch" :stroke="index === 0 || index === 2 ? '#f6d88a' : '#acedd0'"/>
        <use class="sky-trace" :href="'#sky-' + branch" stroke="#fff6c0" stroke-width="3.5"/>
      </g>
    </g>

    <g transform="translate(200 264)">
      <g class="sky-node" style="--start: 660ms">
        <circle r="84" fill="url(#sky-light)"/>
        <circle r="45" fill="#fddb87" fill-opacity=".085" stroke="#ffe8aa" stroke-opacity=".44"/>
        <circle r="39" stroke="#ffeaac" stroke-width="1.3"/>
        <circle r="34" fill="url(#sky-gold)" stroke="#fffdd8" stroke-width="1.5"/>
        <path d="M-16-12Q-7-13 0-7Q7-13 16-12V10Q8 9 0 15Q-8 9-16 10ZM0-7V15" stroke="#0a514b" stroke-width="2.6" stroke-linejoin="round"/>
      </g>
    </g>
    <g stroke="#08584f" stroke-width="2.4" stroke-linejoin="round" stroke-linecap="round">
      <g transform="translate(91 237)">
        <g class="sky-node" style="--start: 1250ms">
          <use href="#sky-station"/>
          <path d="M-8-7L-15 0L-8 7M8-7L15 0L8 7M3-12L-3 12"/>
        </g>
      </g>
      <g transform="translate(184 151)">
        <g class="sky-node" style="--start: 1430ms">
          <use href="#sky-station"/>
          <ellipse cy="-8" rx="12" ry="5"/>
          <path d="M-12-8V8C-12 15 12 15 12 8V-8M-12 0C-12 7 12 7 12 0"/>
        </g>
      </g>
      <g transform="translate(312 228)">
        <g class="sky-node" style="--start: 1610ms">
          <use href="#sky-station"/>
          <path d="M-12 10V1M-4 10V-7M4 10V-2M12 10V-12" stroke-width="4"/>
        </g>
      </g>
    </g>

    <g class="sky-stars" color="#ffdd8d">
      <use href="#sky-spark" x="49" y="202"/>
      <use href="#sky-spark" x="255" y="324"/>
      <use href="#sky-spark" x="246" y="110" transform="translate(74 33) scale(.7)"/>
      <g color="#f8fbe0">
        <use href="#sky-spark" x="153" y="333"/>
        <use href="#sky-spark" x="353" y="307"/>
        <use href="#sky-spark" x="218" y="195"/>
      </g>
    </g>
    <ellipse cx="200" cy="500" rx="178" ry="28" fill="url(#sky-shadow)"/>
    <g class="sky-book">
      <use href="#sky-volume"/>
      <use href="#sky-volume" transform="translate(400 0) scale(-1 1)"/>
      <path d="M180 489Q200 503 220 489L215 497Q200 509 185 497Z" fill="#093f3c"/>
      <use href="#sky-page" class="sky-open"/>
      <g transform="translate(400 0) scale(-1 1)"><use href="#sky-page" class="sky-open"/></g>
      <path d="M200 405V475" stroke="#85bba2"/>
      <path d="M253 401Q262 394 273 392L291 467L281 463L274 473Z" fill="#04453e" opacity=".17"/>
      <path d="M249 399Q257 393 268 390L286 466L275 460L268 473Z" fill="url(#sky-ribbon)"/>
      <path d="M252 400L269 466L275 456L282 460L266 393" stroke="#ffe2a2" stroke-width="1.1"/>
    </g>
  </svg>
</template>

<style scoped>
.knowledge-sky {
  position: absolute;
  inset: 80px 0 18px;
  width: 100%;
  height: calc(100% - 98px);
  pointer-events: none;
}
.sky-trace { opacity: 0; }
@media (max-width: 740px) {
  .knowledge-sky { inset: 0 2% 0 auto; width: 60%; height: 100%; }
}
@media (min-width: 741px) and (max-height: 590px) {
  .knowledge-sky { inset: 36px 0 0; height: calc(100% - 36px); }
}
@media (prefers-reduced-motion: no-preference) {
  .sky-book { animation: settle .76s cubic-bezier(.22,1,.36,1) backwards; }
  .sky-open {
    transform-origin: 200px 476px;
    animation: unfold .84s cubic-bezier(.22,1,.36,1) backwards;
  }
  .sky-line {
    stroke-dasharray: 1;
    animation: draw .58s ease-in-out var(--start) backwards;
  }
  .sky-trace {
    stroke-dasharray: .07 1;
    animation: travel .64s ease-in-out var(--start) backwards;
  }
  .sky-node { animation: light .54s cubic-bezier(.22,1,.36,1) var(--start) backwards; }
  .sky-detail { animation: reveal 1.25s ease-out 1.08s backwards; }
  .sky-stars { animation: settle 1.25s ease-out 1.42s backwards; }
}
@keyframes settle { from { opacity: 0; transform: translateY(14px); } }
@keyframes unfold { from { transform: scale(.76,1.18); } }
@keyframes draw { from { stroke-dashoffset: 1; } to { stroke-dashoffset: 0; } }
@keyframes travel {
  from { opacity: 0; stroke-dashoffset: .07; }
  24%, 72% { opacity: 1; }
  to { opacity: 0; stroke-dashoffset: -1; }
}
@keyframes light { from { opacity: 0; transform: scale(.76); } }
@keyframes reveal { from { opacity: 0; } }
</style>

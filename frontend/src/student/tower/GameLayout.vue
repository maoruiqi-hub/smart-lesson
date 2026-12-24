<template>
  <div class="trial">
    <slot />
    <div class="turn-device" role="status">请旋转设备，横屏继续试炼</div>
  </div>
</template>

<style>
.trial {
  --ink:#173b5a;
  --blue:#175589;
  --sky:#d9f0ff url('./art/island.webp') center/cover;
  --shadow:0 12px 42px #205a811a;
  position:fixed; inset:0; isolation:isolate; overflow:hidden;
  background:var(--sky); color:var(--ink); font:16px/1.5 system-ui,sans-serif;
}
.trial .turn-device {display:none}
.trial header {background:linear-gradient(110deg,#122e52,#255782 55%,#112e4f);border-bottom:2px solid #e5c280;color:#fff8e4;box-shadow:0 4px 16px #10335d42}
.trial header :is(button,.exit){border:1px solid #ffebbd96;color:white;background:#ffffff12;border-radius:8px 16px}
.trial header small {color:#d0e9f4}
.trial header .stats {color:#fff8e4}
.trial header .stats b {color:#ff8985}
.trial header .stats span+span b {color:#ffd278}
.trial .primary {box-shadow:inset 0 1px 0 #fff7,0 3px 0 #0f3451}
.trial :where(button,.exit) {
  display:inline-flex; align-items:center; justify-content:center; font:inherit;
  min-height:44px; padding:8px 16px; text-decoration:none; cursor:pointer;
  border:1px solid #beddeb; border-radius:14px; background:#fff; color:#145274;
}
.trial :where(button,.exit):focus-visible {outline:3px solid #095f91;outline-offset:3px}
.trial .primary {background:linear-gradient(120deg,#216e98,#174475);color:white;border-color:transparent;font-weight:600}
.trial .danger {background:#fff4f1;color:#a83235;border-color:#f2cec7}
.trial button:disabled {opacity:.6;cursor:default}
.trial .panel {
  background:linear-gradient(145deg,#fffffff9,#f5fbfffa);border:1px solid white;border-radius:10px 26px;box-shadow:0 12px 42px #10336140,inset 0 0 0 4px #fff,inset 0 0 0 5px #d7bd86;
  color:var(--ink); padding:clamp(18px,3vw,40px); overflow:auto; overflow-wrap:anywhere;
}
.trial .actions {display:flex;flex-wrap:wrap;gap:10px;margin-top:20px}
.trial .message {background:#fff7db;color:#744510;border-radius:12px;padding:10px 14px}
.trial .eyebrow {font-size:14px;letter-spacing:.08em;color:#17638b;font-weight:600}
@media(hover:hover){
  .trial :where(button,.exit):not(:disabled):hover {filter:brightness(.96)}
}
@media(orientation:portrait) and (max-width:650px) {
  .trial .turn-device {position:absolute;inset:0;z-index:10;display:grid;place-items:center;background:var(--sky)}
  .trial dialog[open] {visibility:hidden}
  .trial dialog[open]::backdrop {background:transparent}
}
</style>

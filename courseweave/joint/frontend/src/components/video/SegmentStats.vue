<script setup lang="ts">
import { Clock } from '@element-plus/icons-vue'
import { clock, pct, type Bucket } from '../../api/videoStudy'

defineProps<{ segment: Bucket }>()
</script>

<template>
  <section class="segment" aria-label="片段观看统计">
    <dl>
      <div class="interval">
        <dt><el-icon aria-hidden="true"><Clock /></el-icon>当前片段</dt>
        <dd><time>{{ clock(segment.start) }}</time><span class="dash">–</span><time>{{ clock(segment.end) }}</time></dd>
      </div>
      <div class="coverage">
        <dt>片段覆盖率</dt>
        <dd>
          {{ pct(segment.rate) }}
          <el-progress v-if="segment.rate != null" :percentage="segment.rate" :show-text="false"
            :stroke-width="6" aria-hidden="true" />
        </dd>
      </div>
      <div>
        <dt>观看 / 应学人数</dt>
        <dd>{{ segment.viewers }}<span class="total"> / {{ segment.expected }} 人</span></dd>
      </div>
      <div>
        <dt>重复观看人数</dt>
        <dd>{{ segment.reviewers }} <span>人</span></dd>
      </div>
      <div>
        <dt>重复时长</dt>
        <dd>{{ segment.repeated }} <span>秒</span></dd>
      </div>
      <div>
        <dt>平均覆盖时长</dt>
        <dd v-if="segment.average != null">{{ segment.average }} <span>秒</span></dd>
        <dd v-else>—</dd>
      </div>
      <div>
        <dt>累计时长</dt>
        <dd>{{ segment.content }} <span>秒</span></dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.segment { container-type:inline-size; padding:12px 0 2px; }
dl {
  display:grid;
  grid-template-columns:minmax(max-content,1.35fr) 1.8fr 1.2fr 1fr .9fr 1.1fr .9fr;
  gap:16px;
  align-items:start;
  margin:0;
  font-variant-numeric:tabular-nums;
}
dt { display:flex; align-items:center; gap:6px; color:#526870; font-size:14px; line-height:20px; }
dd { margin:5px 0 0; font-size:20px; line-height:26px; font-weight:600; color:#193e4a; }
dd span { color:#526870; font-size:14px; font-weight:400; }
.interval dd { font-size:18px; }
time { display:inline-block; }
.dash { margin:0 5px; }
.total { font-size:16px; }
.coverage dd { display:flex; align-items:center; gap:12px; color:var(--el-color-primary); }
.coverage .el-progress { flex:1; max-width:120px; margin-right:10px; }
/* Keep the fill aligned with the value as the pointer crosses adjacent slices. */
.coverage :deep(.el-progress-bar__inner) { transition:none; }
@container (max-width:960px) {
  dl { grid-template-columns:minmax(max-content,1fr) repeat(3,minmax(0,1fr)); }
  .coverage { grid-column:span 2; }
  .coverage .el-progress { max-width:200px; }
}
@container (max-width:650px) {
  dl { grid-template-columns:repeat(2,minmax(0,1fr)); }
  .interval { grid-column:1/-1; display:flex; align-items:center; gap:12px; }
  .interval dd { margin:0; }
  .coverage { grid-column:auto; }
  .coverage .el-progress { margin:0; }
}
@container (max-width:340px) {
  dl { column-gap:10px; }
  dt { font-size:13px; }
  dd { font-size:18px; }
  .coverage dd { gap:6px; }
  .interval { flex-wrap:wrap; gap:4px 10px; }
}
@container (max-width:225px) {
  dl { grid-template-columns:1fr; gap:10px; }
  dl > div { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:0 8px; }
  dd { margin:0; }
  .coverage dd { flex:1; }
}
</style>

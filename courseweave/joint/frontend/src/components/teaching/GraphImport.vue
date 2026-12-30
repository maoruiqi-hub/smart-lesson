<script setup lang="ts">
import SourceExcerpt from '../shared/SourceExcerpt.vue'
import { ref,computed,watch } from 'vue'
import { useRoute,useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { UploadFilled, Delete, Plus, Right, MagicStick } from '@element-plus/icons-vue'
import { teaching } from '../../stores/teaching'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { inspect,post,studio,type Candidate,type Inspection,type Link,type Preview } from '../../api/teaching'
const {confirmed,refreshKnowledge,edges}=useCourseKnowledge()
const file=ref<File>(), report=ref<Inspection>(), batch=ref(0),focus=ref(''),engine=ref<'course'|'rules'>('rules'),open=ref(false),busy=ref(false)
const route=useRoute(),router=useRouter()
watch(()=>route.query.action,action=>{
  if(action!=='import')return
  open.value=true
  const query={...route.query}
  delete query.action
  void router.replace({path:route.path,query,hash:route.hash})
},{immediate:true})
const ai=computed(()=>engine.value!=='rules')
const shareSources=ref(false)
const ticket=ref(''),method=ref(''),omitted=ref(0),chapter=ref<number>()
const picks=ref<(Candidate & {use:boolean;existingId?:number;chapterId?:number})[]>([])
const candidates=ref<Link[]>([])
const links=computed(()=>{
  const codes=new Set(chosen.value.map(n=>n.code))
  return candidates.value.filter(e=>(!e.from||codes.has(e.from))&&(!e.to||codes.has(e.to)))
})
function existingLink(link:Link){
  const id=(code:string)=>picks.value.find(n=>n.code===code)?.existingId
  return edges.value.some(e=>e.sourceNodeId===id(link.from)&&e.targetNodeId===id(link.to)&&e.relationType===link.type)
}
const chosen=computed(()=>picks.value.filter(n=>n.use))
const flaggedCount=computed(()=>picks.value.filter(n=>n.warning).length)
const catalog=computed(()=>teaching.course?.catalogNodes||[])
const names:Record<string,string>={PREREQUISITE:'先修于',RELATED:'相关',CONTAINS:'包含'}
function reset(){shareSources.value=false;ticket.value='';picks.value=[];candidates.value=[]}
watch(ai,enabled=>{if(enabled&&batch.value<0)batch.value=0})
watch(chapter,id=>picks.value.forEach(n=>n.chapterId=id))
async function choose(f:{raw?:File}){
  if(!f.raw)return
  file.value=f.raw;report.value=undefined;reset();batch.value=0;busy.value=true
  try{
    const info=await inspect(f.raw)
    report.value=info
    engine.value=info.courseConfigured || info.difyConfigured?'course':'rules'
    focus.value=''
    chapter.value=undefined
  }finally{busy.value=false}
}
async function extract(){
  if(!file.value||busy.value)return
  const data=new FormData()
  data.append('file',file.value);data.append('batch',String(batch.value));data.append('ai',String(ai.value));data.append('engine','auto');data.append('focus',focus.value)
  busy.value=true
  try{
    const result=await post<Preview>(studio+'/preview',data)
    ticket.value=result.ticket;method.value=ai.value?'AI 提取':'本地提取';omitted.value=result.preview.omitted
    // 首个命中可能只是示例末尾的 print，不能用它替整批新点选章。
    const reused=new Set(result.preview.nodes.map(n=>n.reuse).filter(Boolean))
    const chapters=new Set(confirmed.value.filter(n=>reused.has(n.id)).map(n=>n.catalogNodeId))
    chapter.value=chapters.size===1?[...chapters][0]??undefined:undefined
    picks.value=result.preview.nodes.map(n=>({...n,use:!n.warning,existingId:n.reuse,chapterId:chapter.value}))
    candidates.value=result.preview.edges
    document.querySelector('.cw-import .el-dialog__body')?.scrollTo(0,0)
  }finally{busy.value=false}
}
function exportSuggestions(){
  const rows=chosen.value.map(n=>({name:n.name,chapterId:n.chapterId,existingId:n.existingId,description:n.description,evidence:n.evidence,code:n.code}))
  const content=JSON.stringify({file:file.value?.name,nodes:rows,edges:links.value.filter(e=>rows.some(n=>n.code===e.from)&&rows.some(n=>n.code===e.to))},null,2)
  const a=document.createElement('a')
  a.href=URL.createObjectURL(new Blob([content],{type:'application/json'}))
  a.download='知识点建议.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
async function save(){
  if(!chosen.value.length||busy.value)return
  if(chosen.value.some(n=>!n.name.trim()||(!n.existingId&&!n.chapterId)))return ElMessage.warning('请核对名称和所属章节')
  const codes=new Set(chosen.value.map(n=>n.code))
  if(links.value.some(l=>!codes.has(l.from)||!codes.has(l.to)||l.from===l.to))return ElMessage.warning('请修正或移除失效的关系')
  busy.value=true
  try{
    await post(studio+'/confirm',{ticket:ticket.value,shareSources:shareSources.value,nodes:chosen.value.map(({name,code,description,existingId,chapterId})=>({name,code,description,existingId,chapterId})),edges:links.value})
    await refreshKnowledge()
    ElMessage.success('已更新图谱，选中节点可查看原文')
    reset()
    if(report.value&&batch.value>=0&&batch.value+1<report.value.batches.length)batch.value++
    else {open.value=false;file.value=undefined;report.value=undefined}
  }finally{busy.value=false}
}
</script>
<template>
  <el-button :icon="MagicStick" type="primary" @click="open=true">{{ticket?'继续核对':'从课件构图'}}</el-button>
  <el-dialog v-model="open" class="cw-import editor-dialog" width="min(920px,95vw)" :title="ticket?'核对知识点与关系':'从课件构图'" :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy" append-to-body>
    <div class="import-body" v-loading="busy" :element-loading-text="ai&&report?'正在提取知识点和关系…':'正在处理材料…'">
      <template v-if="!ticket">
        <el-upload drag :auto-upload="false" :show-file-list="false" :on-change="choose" accept=".pdf,.pptx,.docx,.txt,.md,.py,.csv,.srt,.vtt">
          <el-icon size="32" color="var(--el-color-primary)"><UploadFilled/></el-icon>
          <h3>{{file?.name||'拖入课件或点击选择'}}</h3>
          <span>PDF、PPTX、Word、文本或字幕 · 20 MB 以内</span>
        </el-upload>
        <template v-if="report">
          <div class="spread"><b>核对原文</b><el-select v-model="batch" aria-label="处理批次" style="width:225px">
            <el-option v-if="!ai&&report.batches.length>1" :value="-1" label="全文合并核对（本地）"/>
            <el-option v-for="(b,i) in report.batches" :key="i" :value="i" :label="'第 '+(i+1)+' 批 · '+b.first+' 至 '+b.last"/>
          </el-select></div>
          <SourceExcerpt label="课件摘录" :text="report.batches[Math.max(0,batch)]?.excerpt" />
          <div class="matches" v-if="report.matches.length">已有关联候选 <el-tag v-for="m in report.matches" :key="m.id">{{m.name}}</el-tag></div>
          <section class="methods">
            <b>提取方式</b>
            <el-radio-group v-model="engine" aria-label="提取方式">
              <el-radio v-if="report.courseConfigured || report.difyConfigured" value="course">AI 提取</el-radio>
              <el-radio value="rules">本地提取</el-radio>
            </el-radio-group>
            <small v-if="ai">本批正文和教学侧重将发送至教学服务。请核对知识点和先修关系后再保存。</small>
            <small v-else>本地按标题和正文匹配，可选全文合并。先修关系来自课程图谱或原文明确声明，需核对后采用。</small>
          </section>
          <el-input v-if="ai" v-model="focus" maxlength="500" placeholder="教学侧重（选填），例如分开提取左连接与一对多匹配"/>

        </template>
      </template>
      <template v-else>
        <el-checkbox class="source-sharing" v-if="teaching.course?.canEdit" v-model="shareSources" :disabled="busy">向本课程任课教师共享本批选中点的文件名、位置和原文摘录</el-checkbox>
        <div class="spread"><div><b>{{file?.name}}</b><div class="source-label">{{method}} · {{batch<0?'全文':'第 '+(batch+1)+' 批'}} · 选中 {{chosen.length}} / {{picks.length}} 个知识点</div></div><el-select v-model="chapter" placeholder="统一设置新增点的章节" filterable style="width:265px">
          <el-option v-for="c in catalog" :key="c.id" :label="c.title" :value="c.id"/>
        </el-select></div>
        <small v-if="chosen.some(n=>!n.existingId&&!n.chapterId)">请为新增知识点选择章节。命中多个章节或没有章节依据时不自动分配。</small>
        <el-alert v-if="omitted" type="warning" :closable="false" :title="omitted+' 项未在原文中找到，已排除'"/>
        <el-alert v-if="flaggedCount" type="warning" :closable="false" :title="flaggedCount+' 项疑似代码符号，已默认取消勾选，请核对后再决定是否采用'"/>
        <article v-for="n in picks" :key="n.code">
          <div class="line">
            <el-checkbox v-model="n.use" :aria-label="'选用'+n.name"/>
            <el-input v-model="n.name" :disabled="!n.use||!!n.existingId" maxlength="128" aria-label="名称"/>
            <el-select v-model="n.existingId" filterable clearable placeholder="新增知识点" aria-label="复用已有点">
              <el-option v-for="k in confirmed" :key="k.id" :label="k.nodeName" :value="k.id"/>
            </el-select>
            <el-select v-if="!n.existingId" v-model="n.chapterId" filterable placeholder="所属章节" aria-label="所属章节">
              <el-option v-for="c in catalog" :key="c.id" :label="c.title" :value="c.id"/>
            </el-select><el-tag v-else>复用 · 不改原点</el-tag>
          </div>
          <div v-if="n.warning" class="flag-row">
            <el-tag class="flag-tag" type="warning" effect="light" size="small" disable-transitions>{{n.warning}}</el-tag>
            <small>默认不勾选；确认为独立知识点后再勾选并核对名称</small>
          </div>
          <el-input v-if="n.use&&!n.existingId" v-model="n.description" type="textarea" autosize maxlength="1000" placeholder="知识点说明"/>
          <SourceExcerpt :label="n.evidence.location" :text="n.evidence.text" />
        </article>
        <small v-if="!ai && file?.name.toLowerCase().endsWith('.md')">本地仅读取原文明确标注的「先修关系：甲 → 乙」，两端须对应唯一候选。箭头从先学指向后学，请逐条核对。</small>
        <div class="spread"><b>知识关系 · {{links.length}}</b><el-button :icon="Plus" :disabled="chosen.length<2" @click="candidates.push({from:'',to:'',type:'PREREQUISITE'})">添加关系</el-button></div>
        <small v-if="candidates.length>links.length">另有 {{candidates.length-links.length}} 条关系涉及未选知识点，重新勾选后可核对。</small>
        <small v-if="links.length">其中 {{links.filter(existingLink).length}} 条与当前课程图谱一致。其他为候选，请核对方向。</small>
        <div class="edge" v-for="(e,i) in links" :key="i">
          <el-select v-model="e.from" aria-label="起点"><el-option v-for="n in chosen" :key="n.code" :value="n.code" :label="confirmed.find(x=>x.id===n.existingId)?.nodeName||n.name"/></el-select>
          <el-select v-model="e.type" aria-label="关系类型"><el-option v-for="(label,id) in names" :key="id" :value="id" :label="label"/></el-select>
          <el-icon><Right/></el-icon>
          <el-select v-model="e.to" aria-label="终点"><el-option v-for="n in chosen" :key="n.code" :value="n.code" :label="confirmed.find(x=>x.id===n.existingId)?.nodeName||n.name"/></el-select>
          <el-button text :icon="Delete" aria-label="移除关系" @click="candidates.splice(candidates.indexOf(e),1)"/>
        </div>
      </template>
    </div>
    <template #footer>
      <el-button :disabled="busy" @click="ticket?reset():open=false">{{ticket?'重新提取':'取消'}}</el-button>
      <el-button v-if="ticket&&!teaching.course?.canEdit" type="primary" :disabled="busy||!chosen.length" @click="exportSuggestions">导出建议给课程维护教师</el-button>
      <el-button v-else-if="ticket" type="primary" :disabled="busy||!chosen.length" @click="save">确认采用 {{chosen.length}} 个知识点</el-button>
      <el-button v-else type="primary" :disabled="busy||!report" @click="extract">{{ai?'开始 AI 提取':'生成本地候选'}}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.source-sharing{height:auto;white-space:normal;align-items:flex-start}.source-sharing :deep(.el-checkbox__label){white-space:normal;line-height:1.45}
.methods{display:grid;gap:6px;padding:14px 16px;background:#f3f8f7;border:1px solid #dae9e5;border-radius:8px;line-height:1.6}
.methods .el-radio-group{gap:5px 20px}.methods .el-radio{margin:0}
.source-label{color:var(--el-color-primary);font-size:13px;margin-top:6px}
.import-body{grid-template-columns:minmax(0,1fr);overflow-wrap:anywhere;display:grid;gap:14px;color:#1e3e41}
.spread,.matches,.edge,.line,.flag-row{display:flex;align-items:center;gap:10px;min-width:0}.spread{justify-content:space-between;flex-wrap:wrap}.flag-row{flex-wrap:wrap}.flag-tag{color:#8c4c00;background:#fff7e8;border-color:#f0d29c;font-weight:600}
.matches{flex-wrap:wrap}.edge .el-select:nth-child(2){max-width:122px}article{display:grid;gap:9px;border-bottom:1px solid #e2ebea;padding-bottom:14px}
h3{margin:8px 0}small,span{color:#607579}
@media(max-width:650px){.line,.edge{display:grid;grid-template-columns:auto minmax(0,1fr)}.line .el-select,.line .el-tag{grid-column:2}.edge{grid-template-columns:minmax(0,1fr) auto}.edge .el-select{grid-column:1}.edge>.el-icon{display:none}.edge button{grid-column:2;grid-row:2}.edge .el-select:nth-child(2){max-width:none}}
</style>

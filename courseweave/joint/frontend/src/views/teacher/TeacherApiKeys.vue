<script setup lang="ts">
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'
import { ref,onMounted } from 'vue'
import { ElMessage,ElMessageBox } from 'element-plus'
import { Plus, Refresh, Download } from '@element-plus/icons-vue'
import { assistant,get,post } from '../../api/teaching'
import request from '../../api/request'
import { portable } from '../../stores/portable'

interface KeyRow {
  id:number
  createdAt:string
  expiresAt:string|null
  grant:{label:string;preview:boolean;suffix?:string;lastUsedAt?:string;disabled?:boolean}
}
const api=assistant+'/grants'
const rows=ref<KeyRow[]>([])
const busy=ref(false),loading=ref(false),failed=ref(false),open=ref(false)
const label=ref('Agent'),preview=ref(false),secret=ref('')
const date=(v?:string)=>v?v.replace('T',' ').slice(0,19):'尚未使用'
const url=location.origin+'/wenshu-cli.zip'
async function load(){
  loading.value=true
  try{rows.value=await get<KeyRow[]>(api);failed.value=false}
  catch{failed.value=true}
  finally{loading.value=false}
}
onMounted(load)
async function copy(value:string){
  try{await navigator.clipboard.writeText(value);ElMessage.success('已复制')}
  catch{ElMessage.warning('浏览器未允许复制，请手动复制')}
}
function create(){
  label.value='Agent'
  preview.value=false
  secret.value=''
  open.value=true
}
async function issue(){
  if(busy.value||!label.value.trim()||secret.value)return
  busy.value=true
  try{
    const result=await post<{token:string}>(api,{label:label.value.trim(),hours:0,previewOnly:preview.value,drafts:false})
    secret.value=result.token
    await load()
  }finally{busy.value=false}
}
async function change(row:KeyRow,remove=false){
  if(busy.value)return
  const action=remove?'撤销':row.grant.disabled?'启用':'停用'
  const note=remove?'撤销后无法恢复，使用此密钥的设备和待确认预览将失效。':row.grant.disabled?'使用此密钥的设备将恢复访问。':'使用此密钥的设备将暂停访问，可随时重新启用。'
  if(!await ElMessageBox.confirm(note,action+'「'+row.grant.label+'」？',{confirmButtonText:action,cancelButtonText:'取消'}).then(()=>true,()=>false))return
  busy.value=true
  try{
    if(remove)await request.delete(api+'/'+row.id)
    else await post(api+'/'+row.id+'/state',{enabled:!!row.grant.disabled})
    ElMessage.success('已'+action)
    await load()
  }finally{busy.value=false}
}
const instructions='请从 '+url+' 下载文枢 CLI，解压至本机固定的用户工具目录。使用 Python 3.10 或更新版本运行 python agent.py config，按输出注册名为 wenshu 的本地 MCP 连接器。给我打开本机终端运行 python wenshu.py login，让我自己输入密钥。不要在聊天中索取或记录密钥。完成后运行 python wenshu.py status 核对连接，不发布任务。'
</script>
<template>
  <section class="keys">
    <WorkspaceHeading title="外部 Agent">
      <div class="tools">
        <el-button type="primary" :icon="Plus" @click="create">新建密钥</el-button>
        <el-button :icon="Refresh" :loading="loading" :disabled="busy" @click="load">刷新</el-button>
      </div>
    </WorkspaceHeading>
    <div class="panel">
      <p>仅在接入外部 Agent 时创建文枢密钥。内置智能批改和答疑可直接使用。</p>
      <div v-if="failed" role="alert">读取密钥失败，请刷新重试。</div>
      <div v-else v-loading="loading">
        <div v-if="rows.length" class="key-row labels"><span>名称与密钥</span><span>访问权限</span><span>最近使用</span><span>创建时间</span><span>状态</span><span>操作</span></div>
        <div v-for="r in rows" :key="r.id" class="key-row item">
          <div><b>{{r.grant.label}}</b><small>{{r.grant.suffix?'cw_••••'+r.grant.suffix:'旧密钥 #'+r.id}}</small></div>
          <div>{{r.grant.preview?'可提交预览':'只读'}}<small>{{r.expiresAt?date(r.expiresAt)+' 到期':'长期有效'}}</small></div>
          <div><span class="mobile">最近使用　</span>{{date(r.grant.lastUsedAt)}}</div>
          <div><span class="mobile">创建时间　</span>{{date(r.createdAt)}}</div>
          <span :class="{active:!r.grant.disabled}">{{r.grant.disabled?'已停用':'已启用'}}</span>
          <div><el-button link type="primary" :disabled="busy" @click="change(r)">{{r.grant.disabled?'启用':'停用'}}</el-button>
            <el-button link type="danger" :disabled="busy" @click="change(r,true)">撤销</el-button></div>
        </div>
        <p v-if="!rows.length&&!loading" class="empty">暂无密钥。首次接入 Agent 时，点击「新建密钥」。</p>
      </div>
    </div>
    <section class="panel setup">
      <h2>接入 Agent</h2>
      <p>将安装说明交给支持本地 MCP 的 Agent。安装后，在本机终端输入一次密钥即可。</p>
      <p v-if="portable">也可双击文枢目录里的 AGENT.cmd，输入密钥后把生成的配置添加到 Agent。</p>
      <div class="tools"><el-button @click="copy(instructions)">复制安装说明</el-button>
        <a :href="url" download><el-icon><Download/></el-icon>下载 CLI</a></div>
    </section>
    <el-dialog class="editor-dialog" v-model="open" append-to-body :title="secret?'保存 API 密钥':'新建 API 密钥'" width="480px"
      :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @closed="secret=''">
      <div class="key-form" v-if="secret">
        <p>完整密钥只显示这一次。请复制到本机 CLI 的登录提示中，切勿发到聊天或写进连接器配置。</p>
        <el-input :model-value="secret" readonly type="password" show-password aria-label="新建的 API 密钥"/>
      </div>
      <el-form v-else label-position="top" @submit.prevent="issue">
        <el-form-item label="名称"><el-input v-model="label" maxlength="60" :disabled="busy"/></el-form-item>
        <el-form-item label="访问权限"><el-radio-group v-model="preview" :disabled="busy">
          <el-radio :value="false">只读课表和图谱</el-radio><el-radio :value="true">允许提交预览</el-radio>
        </el-radio-group></el-form-item>
        <div class="key-form">密钥长期有效，可随时停用或撤销。助手无权读取学生名单、答卷或成绩，不能发布任务或修改分数。</div>
      </el-form>
      <template #footer>
        <el-button :disabled="busy" @click="open=false">{{secret?'完成':'取消'}}</el-button>
        <el-button v-if="secret" type="primary" @click="copy(secret)">复制密钥</el-button>
        <el-button v-else type="primary" :disabled="!label.trim()" :loading="busy" @click="issue">创建密钥</el-button>
      </template>
    </el-dialog>
  </section>
</template>
<style scoped>
.keys{box-sizing:border-box;width:100%;color:#213f43;line-height:1.6;font-size:14px;container-type:inline-size}
h2,p{margin:0}h2{font-size:16px}
p,.key-form{color:#53696e;line-height:1.75;margin:6px 0 12px}
.panel{background:white;border:1px solid #dce6e8;padding:20px;border-radius:10px;margin:18px 0}
.tools,.tools a{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.tools a{margin-left:10px;color:#076e63;text-decoration:none}
.tools .el-button{margin:0}
.key-row{display:grid;grid-template-columns:1.2fr 1fr 1.25fr 1.25fr .65fr 104px;gap:14px;align-items:center;padding:16px 12px;border-bottom:1px solid #e8eeee;overflow-wrap:anywhere}
.labels{background:#f5f8f9;color:#53696e;border:0;padding-block:10px;margin-top:18px}
small{display:block;color:#627478;font-size:13px}.active{color:#057460}.mobile{display:none}
.empty{text-align:center;padding:26px 0 6px}.setup p{max-width:65em}
@container(max-width:880px){
  .labels{display:none}.mobile{display:inline;color:#627478}
  .item{grid-template-columns:1fr 1fr;padding:16px 0;gap:9px}
  .item>div:nth-child(3),.item>div:nth-child(4){grid-column:1/-1}
  .panel{padding:14px}
}
</style>

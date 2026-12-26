<template>
  <dialog ref="modal" class="glass camp-dialog" :class="{guided:tour, advice:kind==='why', handbook:kind==='help' && !tour}" @cancel.prevent="$emit('close')" @click.self="$emit('close')">
    <article>
      <div class="spread">
        <button v-if="kind==='achievements'" class="link" @click="$emit('close')">返回</button>
        <h2>{{ title }}</h2>
        <button v-if="kind==='study' && !confirmLogout" class="link sign-out" @click="confirmLogout=true">退出登录</button>
        <button v-if="kind!=='achievements'" class="link" aria-label="关闭" @click="$emit('close')">关闭 ×</button>
      </div>
      <div class="line" />
      <FieldGuide v-if="tour" @finish="$emit('close')"/>
      <template v-else-if="confirmLogout">
        <h3>确认退出登录？</h3>
        <p>已提交的作业和登塔进度都会保留。本标签页里没交的草稿、未同步的播放记录和已选答案会被清除。</p>
        <button class="primary" :disabled="signingOut" @click="signOut">确认退出</button>
        <button class="link" @click="confirmLogout=false">留在这里</button>
      </template>
      <template v-else-if="kind === 'help'">
        <HallGuide v-if="hall" />
        <div class="spread settings">
          <label><input type="checkbox" :checked="quiet" @change="display('quiet',$event.target.checked)"/> 减少动效</label>
          <label><input type="checkbox" :checked="larger" @change="display('larger',$event.target.checked)"/> 放大正文</label>
        </div>
        <h3>从营地出发</h3>
        <p>
          点击大厅左上角的头像可以查看角色资料或退出登录。首关答错不扣体力。点「下一关」选择难度，选好后直接开战。之后每次过关都可以继续挑战，或返回塔图切换难度、逛商店、在篝火旁休息。
        </p>
        <h3>遇到守书鸮</h3>
        <p>先练三题，全对可直接过关，答对两题获得一张通用强盾（可带入后续战斗，背包上限 4 盾 / 2 药）。也能直接迎战，过关多得 10 金币。确认后本关锁定打法。</p>
        <h3>对战与备战</h3>
        <p>
          首关之后每场 30 体力，答错扣 12，连续命中造成 10、12、14、16
          点伤害。每场限用一张护盾。普通与精英战答完且存活即可通过，首领战必须击败对手。击败后继续答题，每答对一题恢复 5 生命。击败首领后回满生命。
        </p>
        <p>
          失败或撤退扣 25 生命。每连胜三场恢复
          10。暂停不扣生命，返回营地后可续战。按字母或数字选择，Enter 确认，Esc 暂停。
        </p>
        <button class="btn" @click="startTour">带我走一遍</button>
      </template>
      <template v-else-if="kind === 'bag'">
        <p v-if="!game">开始登塔后，生命、金币和道具按当前课程独立保存。</p>
        <template v-else
          ><p>生命 {{ game.hp }} / 100　 金币 {{ game.gold }}　 连胜 {{ game.streak }}</p>
          <p>
            轻盾 × {{ game.inventory.light || 0 }}　强盾 × {{ game.inventory.strong || 0 }}（共 {{ game.shieldCount ?? ((game.inventory.light || 0) + (game.inventory.strong || 0)) }} / {{ game.maxShields ?? 4 }}）
          </p>
          <small>轻盾抵挡 8 点伤害，强盾抵挡 12 点。每场战斗至多使用 1 张护盾，答对也消耗；恢复药最多携带 {{ game.maxPotions ?? 2 }} 瓶。</small>
          <template v-if="!ended && !game.fight && !game.training && !game.settled && (game.inventory.light || game.inventory.strong)">
            <h3>下一战的第一题</h3>
            <div class="gear">
              <button v-for="mode in ['light','strong']" :key="mode" class="smallAction" :disabled="!game.inventory[mode]" :aria-pressed="preset===mode" @click="prepare(mode)">{{preset===mode?'撤下':'预选'}}{{mode==='strong'?'强盾':'轻盾'}}</button>
            </div>
            <small>只在本标签页生效，出招前可以撤下。复习和备战练习不会用掉它。</small>
          </template>
          <button
            class="btn"
            :disabled="
              busy || !game.inventory.potion || game.hp >= 100 || !!game.fight || !!game.training || game.settled || ended
            "
            @click="$emit('potion')"
          >
            使用恢复药 × {{ game.inventory.potion || 0 }}　{{game.hp>=100?'生命已满':'生命 +'+Math.min(20,100-game.hp)}}
          </button></template
        >
        <div class="spread">
          <button class="link" @click="router.push({name:'DataCenter',query:{courseId,tab:'profile'}})">成长档案 ›</button>
          <button class="link" @click="router.push({name:'DataCenter',query:{courseId,tab:'achievements'}})">我的成就 ›</button>
          <button v-if="!ended && game?.shop && !game.fight && !game.training && !game.settled" class="link"
            @click="locateShop">在塔图定位商店 ›</button>
        </div>
        <small v-if="!ended && game?.shop?.status === 'locked'">商店还没开放。沿塔图的虚线找到相连的关卡，过关后即可购买。</small>
        <button class="link" @click="router.push({ name: 'CourseList' })">切换课程</button>
      </template>
      <slot v-if="!tour && !confirmLogout"/>
    </article>
  </dialog>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { logout } from '../tower/api'
import { getStudentId, getCourseId } from '../../utils/authContext'
import { loadoutFor } from '../tower/turnDraft'
import HallGuide from '../hall/HallGuide.vue'
import { hall } from '../hall/assets'
import FieldGuide from './FieldGuide.vue'
import { quiet, larger, display } from './display'
const props=defineProps({ kind: String, title: String, game: Object, busy: Boolean, ended: Boolean })
const emit = defineEmits(['close', 'potion', 'shop'])
const route = useRoute(), courseId = getCourseId(route)
function locateShop() {
  const { runId, shop } = props.game
  if (route.name === 'TowerMap' && !route.query.reportId && !route.query.view) return emit('shop', shop.nodeId)
  router.push({name:'TowerMap',query:{courseId, runId, nodeId:shop.nodeId, from:'home'}})
}
const tour=ref(props.kind==='tour'), confirmLogout=ref(false), signingOut=ref(false)
const loadout=loadoutFor(getStudentId(),props.game)
const preset=ref(loadout.read())
function prepare(mode) {
  const next=mode===preset.value?'':mode
  if(loadout.set(next)) preset.value=next
  else ElMessage.warning('当前浏览器不能保存预选，请在出招前选择。')
}
const modal = ref(),
  router = useRouter()
onMounted(() => modal.value.showModal())
function startTour() {
  modal.value.scrollTop = 0
  tour.value = true
}
async function signOut() {
  if(signingOut.value) return
  signingOut.value=true
  try {
    await logout(router)
  } catch {
    ElMessage.error('退出失败，请重试')
  } finally { signingOut.value=false }
}
</script>

<style scoped>
.ember .camp-dialog.honor-dialog > article {padding:clamp(16px,2.3vw,28px);gap:10px}
.ember .camp-dialog.honor-dialog > article > .line {display:none}
.ember .camp-dialog.honor-dialog h2 {margin:0}
.ember .camp-dialog.handbook {width:min(94vw,876px);max-height:92dvh}
.ember .camp-dialog.handbook article {padding:clamp(14px,2.5vw,30px);gap:12px}
.ember .camp-dialog.handbook :is(.line,h2,h3,p) {margin:0}
.ember .camp-dialog .sign-out {margin-left:auto;color:#ffbf9c}
@media(max-height:500px){
  .ember .camp-dialog.handbook article {gap:6px;padding:12px 18px}
}
</style>

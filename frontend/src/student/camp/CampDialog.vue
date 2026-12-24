<template>
  <dialog ref="modal" class="glass camp-dialog" @cancel.prevent="$emit('close')" @click.self="$emit('close')">
    <article>
      <div class="spread">
        <h2>{{ title }}</h2>
        <button class="link" aria-label="关闭" @click="$emit('close')">关闭 ×</button>
      </div>
      <div class="line" />
      <template v-if="kind === 'help'">
        <h3>从营地出发</h3>
        <p>
          看学习建议或先做任务。进入塔图后，沿实线完成前置关卡，虚线通往商店和篝火。查看课程内容无需解锁。
        </p>
        <h3>对战与备战</h3>
        <p>
          每场 30 体力，答错扣 12，连续命中造成 10、12、14、16
          点伤害。普通与精英战答完且存活即可通过，首领战必须击败对手。击败后继续答题，每答对一题恢复 5 生命。
        </p>
        <p>
          失败或认输扣 25 生命。每连胜三场恢复
          10。暂停不扣生命，返回营地后可续战。按字母或数字选择，点确认出招，Esc 暂停。
        </p>
      </template>
      <template v-else-if="kind === 'bag'">
        <p v-if="!game">开启新版试炼后，生命、金币和道具按当前课程独立保存。</p>
        <template v-else
          ><p>生命 {{ game.hp }} / 100　 金币 {{ game.gold }}　 连胜 {{ game.streak }}</p>
          <p>
            轻盾 × {{ game.inventory.light || 0 }}　强盾 × {{ game.inventory.strong || 0 }}　专项盾 ×
            {{ game.shields.length }}
          </p>
          <small>轻盾抵挡 8 点伤害，强盾抵挡 12 点。专项盾仅限绑定的精英关使用。每题至多使用一张。</small>
          <button
            class="btn"
            :disabled="
              busy || !game.inventory.potion || game.hp >= 100 || !!game.fight || !!game.training || ended
            "
            @click="$emit('potion')"
          >
            使用恢复药 × {{ game.inventory.potion || 0 }}　生命 +20
          </button></template
        >
        <button class="link" @click="router.push({ name: 'CourseList' })">切换课程</button
        ><button class="link" @click="signOut">退出登录</button>
      </template>
      <slot />
    </article>
  </dialog>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { logout } from '../tower/api'
defineProps({ kind: String, title: String, game: Object, busy: Boolean, ended: Boolean })
defineEmits(['close', 'potion'])
const modal = ref(),
  router = useRouter()
onMounted(() => modal.value.showModal())
async function signOut() {
  try {
    await logout(router)
  } catch {
    ElMessage.error('退出失败，请重试')
  }
}
</script>

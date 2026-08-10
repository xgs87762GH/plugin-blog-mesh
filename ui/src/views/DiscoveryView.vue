<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Toast,
  VAlert,
  VButton,
  VCard,
  VEmpty,
  VEntity,
  VEntityContainer,
  VEntityField,
  VLoading,
  VSpace,
  VStatusDot,
  VTag,
} from '@halo-dev/components'
import {
  isActiveConnection,
  meshConsoleApi,
  type MeshOverview,
  type MeshPeer,
} from '@/api/mesh-console'

const loading = ref(true)
const connecting = ref(false)
const baseUrl = ref('')
const peers = ref<MeshPeer[]>([])
const overview = ref<MeshOverview | null>(null)

const meshOpen = computed(
  () => !!overview.value?.node?.agreementAccepted && !!overview.value?.node?.meshEnabled,
)

const discovered = computed(() => peers.value.filter((p) => p.spec?.status === 'discovered'))
const blocked = computed(() => peers.value.filter((p) => p.spec?.status === 'blocked'))
const connected = computed(() => peers.value.filter((p) => isActiveConnection(p.spec?.status)))

function sourceLabel(source?: string) {
  if (source === 'gossip') return 'Gossip'
  if (source === 'manual') return '手动'
  return source || '—'
}

async function load() {
  loading.value = true
  try {
    const [ov, list] = await Promise.all([meshConsoleApi.overview(), meshConsoleApi.listPeers()])
    overview.value = ov
    peers.value = list || []
  } catch {
    Toast.error('加载发现列表失败')
  } finally {
    loading.value = false
  }
}

async function connect(url: string) {
  if (!url.trim()) {
    Toast.warning('请输入对端 baseUrl')
    return
  }
  connecting.value = true
  try {
    await meshConsoleApi.connect(url.trim())
    Toast.success('连接成功')
    baseUrl.value = ''
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '连接失败，请检查地址与对端协议状态')
  } finally {
    connecting.value = false
  }
}

async function blockPeer(name: string) {
  try {
    await meshConsoleApi.blockPeer(name)
    Toast.success('已屏蔽')
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '屏蔽失败')
  }
}

async function unblockPeer(name: string) {
  try {
    await meshConsoleApi.unblockPeer(name)
    Toast.success('已取消屏蔽')
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '取消屏蔽失败')
  }
}

function extractError(e: unknown): string {
  const anyErr = e as {
    response?: { data?: { detail?: string; title?: string; message?: string } }
    message?: string
  }
  const data = anyErr?.response?.data
  return data?.detail || data?.title || data?.message || anyErr?.message || ''
}

onMounted(load)
</script>

<template>
  <VLoading v-if="loading" />
  <div v-else class="plugin-blog-mesh-section-gap">
    <VAlert
      v-if="!meshOpen"
      type="warning"
      title="尚未启用网格"
      description="签署协议并启用后，才能添加对端与接收 Gossip 发现。"
      :closable="false"
    >
      <template #actions>
        <RouterLink :to="{ name: 'BlogMeshSettings' }">
          <VButton type="primary" size="sm">前往协议与设置</VButton>
        </RouterLink>
      </template>
    </VAlert>

    <div class="plugin-blog-mesh-stats">
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ discovered.length }}</div>
        <div class="plugin-blog-mesh-stat__label">仅发现</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">
          {{ overview?.activeConnectionCount ?? connected.length }}
          <span class="plugin-blog-mesh-muted">/ {{ overview?.maxConnectPeers ?? 200 }}</span>
        </div>
        <div class="plugin-blog-mesh-stat__label">已连接 / 上限</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ blocked.length }}</div>
        <div class="plugin-blog-mesh-stat__label">已屏蔽</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ overview?.discoveryMaxPeers ?? 200 }}</div>
        <div class="plugin-blog-mesh-stat__label">发现上限</div>
      </div>
    </div>

    <VCard title="手动添加对端">
      <p class="plugin-blog-mesh-muted" style="margin-bottom: 0.75rem">
        冷启动需手动填写第一个对端。Gossip 只会进入发现列表，不会自动连接。达到连接上限后无法再连新站。
        <RouterLink class="plugin-blog-mesh-link" :to="{ name: 'BlogMeshAbout' }">状态说明 →</RouterLink>
      </p>
      <div class="plugin-blog-mesh-toolbar">
        <div class="plugin-blog-mesh-toolbar__grow">
          <input
            v-model="baseUrl"
            class="plugin-blog-mesh-input"
            placeholder="https://peer.example.com 或 http://halo-a:8090"
            :disabled="!meshOpen"
            @keyup.enter="connect(baseUrl)"
          />
        </div>
        <VButton
          type="primary"
          :loading="connecting"
          :disabled="!meshOpen"
          @click="connect(baseUrl)"
        >
          添加并连接
        </VButton>
      </div>
    </VCard>

    <VCard :title="`发现列表（${discovered.length}）`">
      <VEmpty
        v-if="discovered.length === 0"
        title="暂无发现节点"
        message="连接至少一个对端后，定时任务会从对方 /peers 拉取邻居卡片。"
      />
      <VEntityContainer v-else>
        <VEntity v-for="peer in discovered" :key="peer.metadata.name">
          <template #start>
            <VEntityField
              :title="peer.spec?.displayName || peer.metadata.name"
              :description="peer.spec?.baseUrl"
            >
              <template #extra>
                <VSpace>
                  <VStatusDot state="default" text="仅发现" />
                  <VTag>{{ sourceLabel(peer.spec?.source) }}</VTag>
                </VSpace>
              </template>
            </VEntityField>
          </template>
          <template #end>
            <VEntityField width="200px">
              <div class="plugin-blog-mesh-actions-inline">
                <VButton
                  size="sm"
                  type="primary"
                  :disabled="!meshOpen || !peer.spec?.baseUrl"
                  @click="connect(peer.spec?.baseUrl || '')"
                >
                  连接
                </VButton>
                <VButton size="sm" type="danger" @click="blockPeer(peer.metadata.name)">
                  屏蔽
                </VButton>
              </div>
            </VEntityField>
          </template>
        </VEntity>
      </VEntityContainer>
    </VCard>

    <VCard :title="`已屏蔽（${blocked.length}）`">
      <VEmpty v-if="blocked.length === 0" title="暂无屏蔽" message="屏蔽后不占连接名额，也无法再连接。" />
      <VEntityContainer v-else>
        <VEntity v-for="peer in blocked" :key="peer.metadata.name">
          <template #start>
            <VEntityField
              :title="peer.spec?.displayName || peer.metadata.name"
              :description="peer.spec?.baseUrl"
            >
              <template #extra>
                <VStatusDot state="error" text="已屏蔽" />
              </template>
            </VEntityField>
          </template>
          <template #end>
            <VEntityField width="120px">
              <VButton size="sm" @click="unblockPeer(peer.metadata.name)">取消屏蔽</VButton>
            </VEntityField>
          </template>
        </VEntity>
      </VEntityContainer>
    </VCard>

    <VCard :title="`已连接摘要（${connected.length}）`">
      <VEmpty
        v-if="connected.length === 0"
        title="暂无连接"
        message="先手动添加一个对端，网格才会开始同步与发现。"
      />
      <VEntityContainer v-else>
        <VEntity v-for="peer in connected" :key="peer.metadata.name">
          <template #start>
            <VEntityField
              :title="peer.spec?.displayName || peer.metadata.name"
              :description="peer.spec?.baseUrl"
            />
          </template>
          <template #end>
            <VEntityField width="100px">
              <RouterLink class="plugin-blog-mesh-link" :to="{ name: 'BlogMeshMy' }">
                去管理
              </RouterLink>
            </VEntityField>
          </template>
        </VEntity>
      </VEntityContainer>
    </VCard>
  </div>
</template>

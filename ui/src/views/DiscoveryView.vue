<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Toast,
  VAlert,
  VButton,
  VCard,
  VEmpty,
  VLoading,
  VTag,
} from '@halo-dev/components'
import {
  isActiveConnection,
  meshConsoleApi,
  type InboundConnection,
  type MeshOverview,
  type MeshPeer,
} from '@/api/mesh-console'

const loading = ref(true)
const connectingUrl = ref<string | null>(null)
const syncingName = ref<string | null>(null)
const refreshing = ref(false)
const baseUrl = ref('')
const peers = ref<MeshPeer[]>([])
const inbounds = ref<InboundConnection[]>([])
const overview = ref<MeshOverview | null>(null)

const meshOpen = computed(
  () => !!overview.value?.node?.agreementAccepted && !!overview.value?.node?.meshEnabled,
)

const blocked = computed(() => peers.value.filter((p) => p.spec?.status === 'blocked'))
const connected = computed(() =>
  peers.value.filter((p) => isActiveConnection(p.spec?.status) && !isSelfPeer(p)),
)

function normalizeUrl(raw?: string) {
  if (!raw) return ''
  let u = raw.trim()
  while (u.endsWith('/') && u.length > 1) u = u.slice(0, -1)
  return u.toLowerCase()
}

function isSelfPeer(p: MeshPeer) {
  const localId = overview.value?.node?.nodeId
  const localUrl = normalizeUrl(overview.value?.node?.baseUrl)
  if (localId && p.spec?.nodeId && p.spec.nodeId === localId) return true
  const url = normalizeUrl(p.spec?.baseUrl)
  if (localUrl && url && url === localUrl) return true
  return false
}

/** Hide self; hide discovered peers that already appear as connected. */
const discovered = computed(() => {
  const connectedIds = new Set<string>()
  const connectedUrls = new Set<string>()
  for (const p of connected.value) {
    if (p.spec?.nodeId) connectedIds.add(p.spec.nodeId)
    const url = normalizeUrl(p.spec?.baseUrl)
    if (url) connectedUrls.add(url)
  }
  return peers.value.filter((p) => {
    if (p.spec?.status !== 'discovered') return false
    if (isSelfPeer(p)) return false
    if (p.spec?.nodeId && connectedIds.has(p.spec.nodeId)) return false
    const url = normalizeUrl(p.spec?.baseUrl)
    if (url && connectedUrls.has(url)) return false
    return true
  })
})

const connectedNodeIds = computed(() => {
  const ids = new Set<string>()
  for (const p of connected.value) {
    if (p.spec?.nodeId) ids.add(p.spec.nodeId)
  }
  return ids
})

const pendingInbound = computed(() =>
  inbounds.value.filter((item) => {
    const id = item.spec?.remoteNodeId
    return id && !connectedNodeIds.value.has(id)
  }),
)

function sourceLabel(source?: string) {
  if (source === 'gossip') return 'Gossip'
  if (source === 'manual') return '手动'
  return source || '—'
}

function warnSuspiciousDockerUrl(url: string) {
  try {
    const u = new URL(url)
    if (/^halo-[a-z]$/i.test(u.hostname) && u.port && u.port !== '8090') {
      Toast.warning(
        `Docker 互连请用容器端口 8090（例如 http://${u.hostname}:8090），当前是 :${u.port}`,
      )
    }
  } catch {
    // ignore
  }
}

async function load() {
  loading.value = true
  try {
    const [ov, list, inboundList] = await Promise.all([
      meshConsoleApi.overview(),
      meshConsoleApi.listPeers(),
      meshConsoleApi.listInbounds(),
    ])
    overview.value = ov
    peers.value = list || []
    inbounds.value = inboundList || []
  } catch {
    Toast.error('加载发现列表失败')
  } finally {
    loading.value = false
  }
}

async function connect(url: string) {
  const trimmed = url.trim()
  if (!trimmed) {
    Toast.warning('请输入对端 baseUrl')
    return
  }
  warnSuspiciousDockerUrl(trimmed)
  connectingUrl.value = trimmed
  try {
    await meshConsoleApi.connect(trimmed)
    Toast.success('连接成功（已同步文章并拉取发现）')
    baseUrl.value = ''
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '连接失败，请检查地址与对端协议状态')
  } finally {
    connectingUrl.value = null
  }
}

async function refreshDiscovery() {
  if (!meshOpen.value) {
    Toast.warning('请先签署协议并启用网格')
    return
  }
  if (connected.value.length === 0) {
    Toast.warning(
      pendingInbound.value.length > 0
        ? '「立即刷新」只查你主动连出去的站。有人连了你，请先点「回连」，再刷新发现。'
        : '还没有主动连接。先添加对端，或对入站点「回连」。',
    )
    return
  }
  refreshing.value = true
  try {
    const result = await meshConsoleApi.refreshDiscovery()
    const created = result?.created ?? 0
    const queried = result?.queriedPeers ?? connected.value.length
    if (queried === 0) {
      Toast.warning('没有可查询的已连接对端')
    } else if (created > 0) {
      Toast.success(`已向 ${queried} 个对端拉取，新增 ${created} 个发现`)
    } else {
      Toast.success(
        `已向 ${queried} 个对端拉取，暂无新发现（对方若没再连别人，列表会一直为空）`,
      )
    }
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '刷新发现失败')
  } finally {
    refreshing.value = false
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

async function syncPeer(name: string) {
  syncingName.value = name
  try {
    await meshConsoleApi.syncPeer(name)
    Toast.success('已同步文章并刷新发现')
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '同步失败')
  } finally {
    syncingName.value = null
  }
}

async function disconnect(name: string) {
  try {
    await meshConsoleApi.disconnect(name)
    Toast.success('已断开（变为仅发现）')
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '断开失败')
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

async function deletePeer(name: string) {
  if (!window.confirm('确定彻底删除该节点记录？将清除连接与缓存卡片，且不可恢复。')) {
    return
  }
  try {
    await meshConsoleApi.deletePeer(name)
    Toast.success('已删除')
    await load()
  } catch (e: unknown) {
    Toast.error(extractError(e) || '删除失败')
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

    <VAlert
      v-else
      type="info"
      title="连接是单向的"
      description="A 连接 B ≠ B 已连接 A。要互相同步，两边都要点连接/回连。Gossip 只从「我主动连接」的站拉邻居；仅入站不会自动发现别人。"
      :closable="false"
    />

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
        <div class="plugin-blog-mesh-stat__label">我主动连接</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ pendingInbound.length }}</div>
        <div class="plugin-blog-mesh-stat__label">待回连</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">
          {{ overview?.syncIntervalMinutes ?? 30 }}
          <span class="plugin-blog-mesh-muted">分</span>
        </div>
        <div class="plugin-blog-mesh-stat__label">定时同步+发现</div>
      </div>
    </div>

    <VCard v-if="pendingInbound.length > 0" :title="`谁连过我 · 待回连（${pendingInbound.length}）`">
      <p class="plugin-blog-mesh-muted" style="margin-bottom: 0.75rem">
        别人连了你不会自动回连。点「回连」后才会同步对方文章，并可用「立即刷新发现」。
      </p>
      <div class="plugin-blog-mesh-peer-list">
        <div v-for="item in pendingInbound" :key="item.metadata.name" class="plugin-blog-mesh-peer-row">
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              {{ item.spec?.remoteSiteName || item.spec?.remoteNodeId || '未知站点' }}
            </div>
            <code class="plugin-blog-mesh-mono">{{ item.spec?.remoteBaseUrl || '—' }}</code>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton
              size="sm"
              type="primary"
              :loading="connectingUrl === item.spec?.remoteBaseUrl"
              :disabled="!meshOpen || !item.spec?.remoteBaseUrl"
              @click="connect(item.spec?.remoteBaseUrl || '')"
            >
              回连
            </VButton>
          </div>
        </div>
      </div>
    </VCard>

    <VCard title="手动添加对端">
      <p class="plugin-blog-mesh-muted" style="margin-bottom: 0.75rem">
        Docker 联调填 <code class="plugin-blog-mesh-mono">http://halo-b:8090</code>（端口必须是
        <strong>8090</strong>）。
        <RouterLink class="plugin-blog-mesh-link" :to="{ name: 'BlogMeshAbout' }">状态说明 →</RouterLink>
      </p>
      <div class="plugin-blog-mesh-toolbar">
        <div class="plugin-blog-mesh-toolbar__grow">
          <input
            v-model="baseUrl"
            class="plugin-blog-mesh-input"
            placeholder="http://halo-b:8090"
            :disabled="!meshOpen"
            @keyup.enter="connect(baseUrl)"
          />
        </div>
        <VButton
          type="primary"
          :loading="!!connectingUrl && connectingUrl === baseUrl.trim()"
          :disabled="!meshOpen"
          @click="connect(baseUrl)"
        >
          添加并连接
        </VButton>
      </div>
    </VCard>

    <VCard :title="`发现列表（${discovered.length}）`">
      <div class="plugin-blog-mesh-toolbar" style="margin-bottom: 0.75rem">
        <p class="plugin-blog-mesh-muted" style="margin: 0; flex: 1">
          只从「我主动连接」的对端拉取。无主动连接时点刷新会提示原因（按钮可点）。
        </p>
        <VButton type="secondary" :loading="refreshing" :disabled="!meshOpen" @click="refreshDiscovery">
          立即刷新发现
        </VButton>
      </div>
      <VEmpty
        v-if="discovered.length === 0"
        title="暂无发现节点"
        :message="
          connected.length === 0
            ? pendingInbound.length > 0
              ? '有人已连你：请先点上方「回连」，再刷新发现。'
              : '先主动连接一个对端（或回连入站），再点刷新。'
            : '已向已连接站拉取过；若对方没有再连别人，这里会为空。'
        "
      />
      <div v-else class="plugin-blog-mesh-peer-list">
        <div v-for="peer in discovered" :key="peer.metadata.name" class="plugin-blog-mesh-peer-row">
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              {{ peer.spec?.displayName || peer.metadata.name }}
              <VTag style="margin-left: 0.5rem">{{ sourceLabel(peer.spec?.source) }}</VTag>
              <VTag style="margin-left: 0.35rem">仅发现</VTag>
            </div>
            <code class="plugin-blog-mesh-mono">{{ peer.spec?.baseUrl || '—' }}</code>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton
              size="sm"
              type="primary"
              :loading="connectingUrl === peer.spec?.baseUrl"
              :disabled="!meshOpen || !peer.spec?.baseUrl"
              @click="connect(peer.spec?.baseUrl || '')"
            >
              连接
            </VButton>
            <VButton size="sm" type="danger" @click="blockPeer(peer.metadata.name)">屏蔽</VButton>
            <VButton size="sm" @click="deletePeer(peer.metadata.name)">删除</VButton>
          </div>
        </div>
      </div>
    </VCard>

    <VCard :title="`已屏蔽（${blocked.length}）`">
      <VEmpty v-if="blocked.length === 0" title="暂无屏蔽" message="屏蔽后不占连接名额，也无法再连接。" />
      <div v-else class="plugin-blog-mesh-peer-list">
        <div v-for="peer in blocked" :key="peer.metadata.name" class="plugin-blog-mesh-peer-row">
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              {{ peer.spec?.displayName || peer.metadata.name }}
              <VTag style="margin-left: 0.5rem">已屏蔽</VTag>
            </div>
            <code class="plugin-blog-mesh-mono">{{ peer.spec?.baseUrl || '—' }}</code>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton size="sm" @click="unblockPeer(peer.metadata.name)">取消屏蔽</VButton>
            <VButton size="sm" type="danger" @click="deletePeer(peer.metadata.name)">删除</VButton>
          </div>
        </div>
      </div>
    </VCard>

    <VCard :title="`我主动连接（${connected.length}）`">
      <VEmpty
        v-if="connected.length === 0"
        title="暂无主动连接"
        message="主动连接后才会同步对方文章，并参与 Gossip 发现。"
      />
      <div v-else class="plugin-blog-mesh-peer-list">
        <div v-for="peer in connected" :key="peer.metadata.name" class="plugin-blog-mesh-peer-row">
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              {{ peer.spec?.displayName || peer.metadata.name }}
            </div>
            <code class="plugin-blog-mesh-mono">{{ peer.spec?.baseUrl || '—' }}</code>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton
              size="sm"
              :loading="syncingName === peer.metadata.name"
              :disabled="!meshOpen"
              @click="syncPeer(peer.metadata.name)"
            >
              同步
            </VButton>
            <VButton size="sm" @click="disconnect(peer.metadata.name)">断开</VButton>
            <VButton size="sm" type="danger" @click="blockPeer(peer.metadata.name)">屏蔽</VButton>
            <RouterLink class="plugin-blog-mesh-link" :to="{ name: 'BlogMeshMy' }">详情</RouterLink>
          </div>
        </div>
      </div>
    </VCard>
  </div>
</template>

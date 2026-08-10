<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Toast,
  VAlert,
  VButton,
  VCard,
  VDescription,
  VDescriptionItem,
  VEmpty,
  VEntity,
  VEntityContainer,
  VEntityField,
  VLoading,
  VSpace,
  VStatusDot,
  VSwitch,
  VTag,
} from '@halo-dev/components'
import {
  isActiveConnection,
  meshConsoleApi,
  peerFailCount,
  type InboundConnection,
  type MeshConnection,
  type MeshOverview,
  type MeshPeer,
} from '@/api/mesh-console'

const loading = ref(true)
const overview = ref<MeshOverview | null>(null)
const peers = ref<MeshPeer[]>([])
const connections = ref<MeshConnection[]>([])
const inbounds = ref<InboundConnection[]>([])
const displayMap = ref<Record<string, boolean>>({})
const syncingName = ref<string | null>(null)
const connectingUrl = ref<string | null>(null)

const connectedPeers = computed(() =>
  peers.value.filter((p) => isActiveConnection(p.spec?.status)),
)
const meshReady = computed(
  () => !!overview.value?.node?.agreementAccepted && !!overview.value?.node?.meshEnabled,
)

const connectedNodeIds = computed(() => {
  const ids = new Set<string>()
  for (const p of connectedPeers.value) {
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

const connectionByPeer = computed(() => {
  const map: Record<string, MeshConnection> = {}
  for (const conn of connections.value) {
    const key = conn.spec?.peerName || conn.metadata.name
    map[key] = conn
  }
  return map
})

function shortId(id?: string) {
  if (!id) return '—'
  return id.length > 12 ? `${id.slice(0, 8)}…${id.slice(-4)}` : id
}

function formatTime(value?: string) {
  if (!value) return '尚未'
  try {
    return new Date(value).toLocaleString()
  } catch {
    return value
  }
}

function peerStatusText(peer: MeshPeer) {
  const fails = peerFailCount(peer)
  if (fails > 0) {
    return `亚健康(${fails}/${overview.value?.peerHealthFailDeleteThreshold ?? 3})`
  }
  return '已连接'
}

function peerDescription(peer: MeshPeer) {
  const conn = connectionByPeer.value[peer.metadata.name]
  const parts = [
    peer.spec?.baseUrl || '—',
    `探活 ${formatTime(peer.spec?.lastHealthAt)}`,
    `同步 ${formatTime(conn?.spec?.lastSyncAt)}`,
  ]
  if (peer.spec?.lastError) {
    parts.push(`错误: ${peer.spec.lastError}`)
  }
  return parts.join(' · ')
}

async function load() {
  loading.value = true
  try {
    const [ov, list, connList, inboundList] = await Promise.all([
      meshConsoleApi.overview(),
      meshConsoleApi.listPeers(),
      meshConsoleApi.listConnections(),
      meshConsoleApi.listInbounds(),
    ])
    overview.value = ov
    peers.value = list || []
    connections.value = connList || []
    inbounds.value = inboundList || []
    const next: Record<string, boolean> = {}
    for (const peer of connectedPeers.value) {
      const conn = connectionByPeer.value[peer.metadata.name]
      next[peer.metadata.name] =
        displayMap.value[peer.metadata.name] ?? conn?.spec?.displayEnabled !== false
    }
    displayMap.value = next
  } catch {
    Toast.error('加载我的网格失败')
  } finally {
    loading.value = false
  }
}

async function syncPeer(name: string) {
  syncingName.value = name
  try {
    await meshConsoleApi.syncPeer(name)
    Toast.success('已同步文章并刷新发现')
    await load()
  } catch {
    Toast.error('同步失败')
  } finally {
    syncingName.value = null
  }
}

async function connectBack(url?: string) {
  const trimmed = (url || '').trim()
  if (!trimmed) {
    Toast.warning('入站记录缺少对端地址，无法回连')
    return
  }
  connectingUrl.value = trimmed
  try {
    await meshConsoleApi.connect(trimmed)
    Toast.success('回连成功')
    await load()
  } catch {
    Toast.error('回连失败，请检查对方协议与 baseUrl（Docker 用 :8090）')
  } finally {
    connectingUrl.value = null
  }
}

async function disconnect(name: string) {
  try {
    await meshConsoleApi.disconnect(name)
    Toast.success('已断开')
    await load()
  } catch {
    Toast.error('断开失败')
  }
}

async function blockPeer(name: string) {
  try {
    await meshConsoleApi.blockPeer(name)
    Toast.success('已屏蔽')
    await load()
  } catch {
    Toast.error('屏蔽失败')
  }
}

async function toggleDisplay(name: string, enabled: boolean) {
  displayMap.value = { ...displayMap.value, [name]: enabled }
  try {
    await meshConsoleApi.patchConnection(name, enabled)
    Toast.success(enabled ? '已在前台显示' : '已从前台隐藏')
  } catch {
    displayMap.value = { ...displayMap.value, [name]: !enabled }
    Toast.error('更新失败')
  }
}

async function copy(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    Toast.success('已复制')
  } catch {
    Toast.error('复制失败')
  }
}

onMounted(load)
</script>

<template>
  <VLoading v-if="loading" />
  <div v-else class="plugin-blog-mesh-section-gap">
    <VAlert
      :type="meshReady ? 'success' : 'warning'"
      :title="meshReady ? '网格已启用' : '网格尚未启用'"
      :description="
        meshReady
          ? `定时同步+发现每 ${overview?.syncIntervalMinutes ?? 30} 分钟；探活每 ${overview?.healthIntervalMinutes ?? 10} 分钟。点「同步」可立即拉文章并 Gossip。`
          : '请先到「协议与设置」签署协议并启用网格。'
      "
      :closable="false"
    />

    <div class="plugin-blog-mesh-stats">
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">
          {{ overview?.activeConnectionCount ?? connectedPeers.length }}
          <span class="plugin-blog-mesh-muted">/ {{ overview?.maxConnectPeers ?? 200 }}</span>
        </div>
        <div class="plugin-blog-mesh-stat__label">已连接 / 上限</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ inbounds.length }}</div>
        <div class="plugin-blog-mesh-stat__label">谁连过我</div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ overview?.remotePostCount ?? 0 }}</div>
        <div class="plugin-blog-mesh-stat__label">
          <RouterLink class="plugin-blog-mesh-link" :to="{ name: 'BlogMeshPosts' }">
            远程卡片 →
          </RouterLink>
        </div>
      </div>
      <div class="plugin-blog-mesh-stat">
        <div class="plugin-blog-mesh-stat__value">{{ overview?.node?.postCount ?? 0 }}</div>
        <div class="plugin-blog-mesh-stat__label">本站可暴露</div>
      </div>
    </div>

    <VCard title="本站信息">
      <VDescription>
        <VDescriptionItem label="站点" :content="overview?.node?.siteName || '—'" />
        <VDescriptionItem label="nodeId">
          <div class="plugin-blog-mesh-actions-inline">
            <code class="plugin-blog-mesh-mono">{{ shortId(overview?.node?.nodeId) }}</code>
            <VButton
              v-if="overview?.node?.nodeId"
              size="sm"
              @click="copy(overview.node.nodeId!)"
            >
              复制
            </VButton>
          </div>
        </VDescriptionItem>
        <VDescriptionItem label="状态">
          <VStatusDot
            :state="meshReady ? 'success' : 'warning'"
            :text="meshReady ? '已启用' : '未启用'"
          />
        </VDescriptionItem>
        <VDescriptionItem label="暴露 / 许可">
          <VSpace>
            <VTag>{{ overview?.node?.exposeMode || '—' }}</VTag>
            <VTag>{{ overview?.node?.license || '—' }}</VTag>
          </VSpace>
        </VDescriptionItem>
      </VDescription>
    </VCard>

    <VCard :title="`已连接站点（${connectedPeers.length}）`">
      <VEmpty
        v-if="connectedPeers.length === 0"
        title="还没有连接"
        message="先到「发现」添加第一个对端，网格才会开始同步。"
      >
        <template #actions>
          <RouterLink :to="{ name: 'BlogMeshDiscovery' }">
            <VButton type="primary">去发现页</VButton>
          </RouterLink>
        </template>
      </VEmpty>

      <VEntityContainer v-else>
        <VEntity v-for="peer in connectedPeers" :key="peer.metadata.name">
          <template #start>
            <VEntityField
              :title="peer.spec?.displayName || peer.metadata.name"
              :description="peerDescription(peer)"
            >
              <template #extra>
                <VSpace>
                  <VStatusDot
                    :state="peerFailCount(peer) > 0 ? 'warning' : 'success'"
                    :text="peerStatusText(peer)"
                  />
                </VSpace>
              </template>
            </VEntityField>
          </template>
          <template #end>
            <VEntityField width="360px">
              <div class="plugin-blog-mesh-actions-inline">
                <div class="plugin-blog-mesh-actions-inline">
                  <VSwitch
                    :model-value="displayMap[peer.metadata.name] !== false"
                    @update:model-value="toggleDisplay(peer.metadata.name, $event)"
                  />
                  <span class="plugin-blog-mesh-muted">前台显示</span>
                </div>
                <VButton
                  size="sm"
                  :loading="syncingName === peer.metadata.name"
                  @click="syncPeer(peer.metadata.name)"
                >
                  同步
                </VButton>
                <VButton size="sm" @click="disconnect(peer.metadata.name)">断开</VButton>
                <VButton size="sm" type="danger" @click="blockPeer(peer.metadata.name)">
                  屏蔽
                </VButton>
              </div>
            </VEntityField>
          </template>
        </VEntity>
      </VEntityContainer>
    </VCard>

    <VCard :title="`谁连过我（${inbounds.length}）`">
      <p class="plugin-blog-mesh-muted" style="margin-bottom: 0.75rem">
        入站 ≠ 已连接。对方连了你之后，你若也要同步对方文章，请点「回连」。
      </p>
      <VEmpty v-if="inbounds.length === 0" title="暂无入站" message="其他站点连接本站后会出现在这里。" />
      <div v-else class="plugin-blog-mesh-peer-list">
        <div v-for="item in inbounds" :key="item.metadata.name" class="plugin-blog-mesh-peer-row">
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              {{ item.spec?.remoteSiteName || shortId(item.spec?.remoteNodeId) }}
              <VTag
                v-if="item.spec?.remoteNodeId && connectedNodeIds.has(item.spec.remoteNodeId)"
                style="margin-left: 0.5rem"
              >
                已回连
              </VTag>
              <VTag v-else style="margin-left: 0.5rem">仅入站</VTag>
            </div>
            <code class="plugin-blog-mesh-mono">{{ item.spec?.remoteBaseUrl || '—' }}</code>
            <span class="plugin-blog-mesh-muted">最近 {{ item.spec?.lastSeenAt || '—' }}</span>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton
              v-if="!(item.spec?.remoteNodeId && connectedNodeIds.has(item.spec.remoteNodeId))"
              size="sm"
              type="primary"
              :loading="connectingUrl === item.spec?.remoteBaseUrl"
              :disabled="!meshReady || !item.spec?.remoteBaseUrl"
              @click="connectBack(item.spec?.remoteBaseUrl)"
            >
              回连
            </VButton>
          </div>
        </div>
      </div>
      <p v-if="pendingInbound.length > 0" class="plugin-blog-mesh-muted" style="margin-top: 0.75rem">
        还有 {{ pendingInbound.length }} 个入站未回连。
      </p>
    </VCard>
  </div>
</template>

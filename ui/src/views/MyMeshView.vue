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
  type MeshOverview,
  type MeshPeer,
} from '@/api/mesh-console'

const loading = ref(true)
const overview = ref<MeshOverview | null>(null)
const peers = ref<MeshPeer[]>([])
const inbounds = ref<InboundConnection[]>([])
const displayMap = ref<Record<string, boolean>>({})

const connectedPeers = computed(() =>
  peers.value.filter((p) => isActiveConnection(p.spec?.status)),
)
const meshReady = computed(
  () => !!overview.value?.node?.agreementAccepted && !!overview.value?.node?.meshEnabled,
)

function shortId(id?: string) {
  if (!id) return '—'
  return id.length > 12 ? `${id.slice(0, 8)}…${id.slice(-4)}` : id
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
    const next: Record<string, boolean> = {}
    for (const peer of connectedPeers.value) {
      next[peer.metadata.name] = displayMap.value[peer.metadata.name] ?? true
    }
    displayMap.value = next
  } catch {
    Toast.error('加载我的网格失败')
  } finally {
    loading.value = false
  }
}

async function syncPeer(name: string) {
  try {
    await meshConsoleApi.syncPeer(name)
    Toast.success('同步完成')
    await load()
  } catch {
    Toast.error('同步失败')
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
          ? '可同步已连接站点的元数据卡片；发现列表不会自动连接。'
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
              :description="peer.spec?.baseUrl"
            >
              <template #extra>
                <VSpace>
                  <VStatusDot
                    :state="peerFailCount(peer) > 0 ? 'warning' : 'success'"
                    :text="peerFailCount(peer) > 0 ? `亚健康(${peerFailCount(peer)})` : '已连接'"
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
                <VButton size="sm" @click="syncPeer(peer.metadata.name)">同步</VButton>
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
      <VEmpty v-if="inbounds.length === 0" title="暂无入站" message="其他站点连接本站后会出现在这里。" />
      <VEntityContainer v-else>
        <VEntity v-for="item in inbounds" :key="item.metadata.name">
          <template #start>
            <VEntityField
              :title="item.spec?.remoteSiteName || shortId(item.spec?.remoteNodeId)"
              :description="item.spec?.remoteBaseUrl"
            />
          </template>
          <template #end>
            <VEntityField width="180px" :description="`最近 ${item.spec?.lastSeenAt || '—'}`" />
          </template>
        </VEntity>
      </VEntityContainer>
    </VCard>
  </div>
</template>

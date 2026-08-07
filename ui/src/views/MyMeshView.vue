<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Toast, VButton, VCard, VLoading, VSpace } from '@halo-dev/components'
import {
  meshConsoleApi,
  type InboundConnection,
  type MeshOverview,
  type MeshPeer,
  type RemotePostCard,
} from '@/api/mesh-console'

const loading = ref(true)
const overview = ref<MeshOverview | null>(null)
const peers = ref<MeshPeer[]>([])
const inbounds = ref<InboundConnection[]>([])
const remotePosts = ref<RemotePostCard[]>([])

const connectedPeers = computed(() => peers.value.filter((p) => p.spec?.status === 'connected'))

async function load() {
  loading.value = true
  try {
    const [ov, list, inboundList, posts] = await Promise.all([
      meshConsoleApi.overview(),
      meshConsoleApi.listPeers(),
      meshConsoleApi.listInbounds(),
      meshConsoleApi.listRemotePosts(),
    ])
    overview.value = ov
    peers.value = list || []
    inbounds.value = inboundList || []
    remotePosts.value = posts || []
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

async function toggleDisplay(name: string, enabled: boolean) {
  try {
    await meshConsoleApi.patchConnection(name, enabled)
    Toast.success('已更新显示开关')
  } catch {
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
  <div v-else class="flex flex-col gap-4">
    <VCard title="本站状态">
      <div class="grid gap-2 text-sm md:grid-cols-2">
        <div>站点：{{ overview?.node?.siteName || '-' }}</div>
        <div>nodeId：{{ overview?.node?.nodeId || '-' }}</div>
        <div>协议：{{ overview?.node?.agreementAccepted ? '已签署' : '未签署' }}</div>
        <div>网格：{{ overview?.node?.meshEnabled ? '已启用' : '未启用' }}</div>
        <div>暴露：{{ overview?.node?.exposeMode }}</div>
        <div>许可：{{ overview?.node?.license }}</div>
      </div>
      <div class="mt-3">
        <RouterLink :to="{ name: 'BlogMeshSettings' }">
          <VButton size="sm">协议与开放地址</VButton>
        </RouterLink>
      </div>
    </VCard>

    <VCard title="已连接站点">
      <div v-if="connectedPeers.length === 0" class="text-sm text-gray-500">
        暂无连接。
        <RouterLink class="text-blue-600 underline" :to="{ name: 'BlogMeshDiscovery' }">去发现页添加</RouterLink>
      </div>
      <div v-else class="divide-y">
        <div
          v-for="peer in connectedPeers"
          :key="peer.metadata.name"
          class="flex flex-wrap items-center justify-between gap-3 py-3"
        >
          <div>
            <div class="font-medium">{{ peer.spec?.displayName || peer.metadata.name }}</div>
            <div class="text-xs text-gray-500">
              {{ peer.spec?.baseUrl }} · {{ peer.spec?.status }}
            </div>
          </div>
          <VSpace>
            <label class="flex items-center gap-1 text-xs">
              <input
                type="checkbox"
                :checked="true"
                @change="
                  toggleDisplay(
                    peer.metadata.name,
                    ($event.target as HTMLInputElement).checked,
                  )
                "
              />
              前台显示
            </label>
            <VButton size="sm" @click="syncPeer(peer.metadata.name)">立即同步</VButton>
            <VButton size="sm" type="danger" @click="disconnect(peer.metadata.name)">断开</VButton>
          </VSpace>
        </div>
      </div>
    </VCard>

    <VCard title="谁连过我">
      <div v-if="inbounds.length === 0" class="text-sm text-gray-500">暂无入站记录</div>
      <ul v-else class="space-y-2 text-sm">
        <li v-for="item in inbounds" :key="item.metadata.name">
          <div class="font-medium">{{ item.spec?.remoteSiteName || item.spec?.remoteNodeId }}</div>
          <div class="text-xs text-gray-500">
            {{ item.spec?.remoteBaseUrl }} · 最近 {{ item.spec?.lastSeenAt || '-' }}
          </div>
        </li>
      </ul>
    </VCard>

    <VCard title="远程文章卡片缓存">
      <div v-if="remotePosts.length === 0" class="text-sm text-gray-500">暂无缓存卡片</div>
      <div v-else class="space-y-3">
        <div
          v-for="card in remotePosts.slice(0, 20)"
          :key="card.metadata.name"
          class="rounded border px-3 py-2 text-sm"
        >
          <div class="font-medium">{{ card.spec?.title }}</div>
          <div class="text-xs text-gray-500">
            来源 {{ card.spec?.peerDisplayName || card.spec?.peerNodeId }}
          </div>
          <a
            class="text-xs text-blue-600 underline"
            :href="card.spec?.permalink"
            target="_blank"
            rel="noreferrer"
          >
            查看原文
          </a>
        </div>
      </div>
    </VCard>

    <VCard v-if="overview?.urls" title="快捷复制">
      <div class="flex flex-wrap gap-2">
        <VButton
          v-for="(url, key) in overview.urls"
          :key="key"
          size="sm"
          @click="copy(url)"
        >
          复制 {{ key }}
        </VButton>
      </div>
    </VCard>
  </div>
</template>

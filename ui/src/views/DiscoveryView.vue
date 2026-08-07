<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Toast, VButton, VCard, VLoading, VSpace } from '@halo-dev/components'
import { meshConsoleApi, type MeshOverview, type MeshPeer } from '@/api/mesh-console'

const loading = ref(true)
const connecting = ref(false)
const baseUrl = ref('')
const peers = ref<MeshPeer[]>([])
const overview = ref<MeshOverview | null>(null)

const meshOpen = computed(
  () => !!overview.value?.node?.agreementAccepted && !!overview.value?.node?.meshEnabled,
)

const discovered = computed(() =>
  peers.value.filter((p) => p.spec?.status !== 'connected'),
)
const connected = computed(() =>
  peers.value.filter((p) => p.spec?.status === 'connected'),
)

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
  } catch {
    Toast.error('连接失败，请检查地址与对端协议状态')
  } finally {
    connecting.value = false
  }
}

onMounted(load)
</script>

<template>
  <VLoading v-if="loading" />
  <div v-else class="flex flex-col gap-4">
    <VCard v-if="!meshOpen" title="尚未启用网格">
      <p class="mb-3 text-sm text-gray-600">请先签署协议并启用网格，再添加对端。</p>
      <RouterLink :to="{ name: 'BlogMeshSettings' }">
        <VButton type="primary">前往协议与设置</VButton>
      </RouterLink>
    </VCard>

    <VCard title="手动添加对端">
      <div class="flex flex-col gap-3 md:flex-row">
        <input
          v-model="baseUrl"
          class="flex-1 rounded border px-3 py-2 text-sm"
          placeholder="https://peer.example.com"
          :disabled="!meshOpen"
        />
        <VButton type="primary" :loading="connecting" :disabled="!meshOpen" @click="connect(baseUrl)">
          添加并连接
        </VButton>
      </div>
    </VCard>

    <VCard title="发现列表（Gossip / 未连接）">
      <div v-if="discovered.length === 0" class="text-sm text-gray-500">暂无发现节点</div>
      <div v-else class="divide-y">
        <div
          v-for="peer in discovered"
          :key="peer.metadata.name"
          class="flex flex-wrap items-center justify-between gap-3 py-3"
        >
          <div>
            <div class="font-medium">{{ peer.spec?.displayName || peer.metadata.name }}</div>
            <div class="text-xs text-gray-500">
              {{ peer.spec?.baseUrl }} · {{ peer.spec?.status }} · {{ peer.spec?.source }}
            </div>
            <div v-if="peer.spec?.lastError" class="text-xs text-red-500">{{ peer.spec.lastError }}</div>
          </div>
          <VSpace>
            <VButton
              size="sm"
              type="primary"
              :disabled="!meshOpen"
              @click="connect(peer.spec?.baseUrl || '')"
            >
              连接
            </VButton>
          </VSpace>
        </div>
      </div>
    </VCard>

    <VCard title="已连接（摘要）">
      <div v-if="connected.length === 0" class="text-sm text-gray-500">暂无连接，请先添加对端</div>
      <ul v-else class="space-y-2 text-sm">
        <li v-for="peer in connected" :key="peer.metadata.name">
          {{ peer.spec?.displayName || peer.metadata.name }} — {{ peer.spec?.baseUrl }}
        </li>
      </ul>
      <p class="mt-2 text-xs text-gray-500">完整管理请到「我的网格」。</p>
    </VCard>
  </div>
</template>

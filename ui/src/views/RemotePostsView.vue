<script lang="ts" setup>
import { onMounted, ref, watch } from 'vue'
import {
  Toast,
  VEmpty,
  VEntity,
  VEntityContainer,
  VEntityField,
  VLoading,
  VPagination,
} from '@halo-dev/components'
import { meshConsoleApi, type RemotePostCard } from '@/api/mesh-console'

const loading = ref(true)
const items = ref<RemotePostCard[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)

function shortId(id?: string) {
  if (!id) return '—'
  return id.length > 12 ? `${id.slice(0, 8)}…${id.slice(-4)}` : id
}

function formatTime(value?: string) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString()
  } catch {
    return value
  }
}

async function load() {
  loading.value = true
  try {
    const result = await meshConsoleApi.listRemotePosts({ page: page.value, size: size.value })
    items.value = result.items || []
    total.value = result.total || 0
    page.value = result.page || page.value
    size.value = result.size || size.value
  } catch {
    Toast.error('加载远程卡片失败')
  } finally {
    loading.value = false
  }
}

function onPageChange(payload: { page: number; size: number }) {
  page.value = payload.page
  size.value = payload.size
}

watch([page, size], load, { immediate: true })
</script>

<template>
  <div class="plugin-blog-mesh-section-gap">
    <p class="plugin-blog-mesh-muted">
      按发布时间倒序。仅缓存元数据卡片，点击「查看原文」跳转原站全文。
    </p>

    <VLoading v-if="loading" />
    <template v-else>
      <VEmpty
        v-if="items.length === 0"
        title="暂无远程卡片"
        message="连接对端并同步后，卡片会出现在这里。"
      />
      <VEntityContainer v-else>
        <VEntity v-for="card in items" :key="card.metadata.name">
          <template #start>
            <VEntityField
              :title="card.spec?.title || '无标题'"
              :description="`${card.spec?.peerDisplayName || shortId(card.spec?.peerNodeId)} · ${formatTime(card.spec?.publishedAt)}`"
            />
          </template>
          <template #end>
            <VEntityField width="140px">
              <a
                class="plugin-blog-mesh-link"
                :href="card.spec?.permalink"
                target="_blank"
                rel="noreferrer"
              >
                查看原文
              </a>
            </VEntityField>
          </template>
        </VEntity>
      </VEntityContainer>

      <div class="plugin-blog-mesh-toolbar" style="justify-content: flex-end">
        <VPagination
          :page="page"
          :size="size"
          :total="total"
          page-label="页"
          size-label="每页"
          :total-label="`共 ${total} 条`"
          @change="onPageChange"
        />
      </div>
    </template>
  </div>
</template>

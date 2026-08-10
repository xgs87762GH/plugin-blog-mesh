<script lang="ts" setup>
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import {
  Toast,
  VButton,
  VEmpty,
  VLoading,
  VModal,
  VPagination,
  VSpace,
  VTag,
} from '@halo-dev/components'
import {
  meshConsoleApi,
  type MeshOverview,
  type RemotePostCard,
} from '@/api/mesh-console'

const loading = ref(true)
const items = ref<RemotePostCard[]>([])
const overview = ref<MeshOverview | null>(null)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const detailOpen = ref(false)
const detailCard = ref<RemotePostCard | null>(null)

const emptyHint = computed(() => {
  const ov = overview.value
  if (!ov?.node?.agreementAccepted || !ov?.node?.meshEnabled) {
    return '本站尚未签署协议/启用网格。请先到「协议与设置」完成，再连接对端。'
  }
  if ((ov.activeConnectionCount ?? 0) <= 0) {
    return '还没有已连接站点。到「发现」手动连接对端，或点「同步」拉取对方文章卡片。'
  }
  return '已连接但对端可能没有可暴露文章，或对方未签协议（/posts 会 403）。可在「我的网格」对单个站点点「同步」。'
})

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

function formatStat(value?: number | null) {
  return value == null ? '—' : String(value)
}

function statsLine(card: RemotePostCard) {
  const s = card.spec
  return `浏览 ${formatStat(s?.visitCount)} · 点赞 ${formatStat(s?.upvoteCount)} · 评论 ${formatStat(s?.commentCount)}`
}

async function load() {
  loading.value = true
  try {
    const [ov, result] = await Promise.all([
      meshConsoleApi.overview(),
      meshConsoleApi.listRemotePosts({ page: page.value, size: size.value }),
    ])
    overview.value = ov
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

function openOriginal(card: RemotePostCard, event?: Event) {
  event?.stopPropagation()
  event?.preventDefault()
  const url = card.spec?.permalink
  if (!url) {
    Toast.warning('无原文链接')
    return
  }
  window.open(url, '_blank', 'noopener,noreferrer')
}

function onTitleClick(card: RemotePostCard, event: MouseEvent) {
  // Keep native Ctrl/Cmd-click / middle-click behavior via real <a href>.
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) {
    return
  }
  openOriginal(card, event)
}

function openDetail(card: RemotePostCard, event?: Event) {
  event?.stopPropagation()
  detailCard.value = card
  detailOpen.value = true
}

function closeDetail() {
  detailOpen.value = false
  detailCard.value = null
}

watch([page, size], load, { immediate: true })
</script>

<template>
  <div class="plugin-blog-mesh-section-gap">
    <p class="plugin-blog-mesh-muted">
      远程卡片 = 本站缓存的对方文章<strong>元数据</strong>。标题悬停可变色并点击打开原文；「详情」查看统计（同步快照，缺失显示 —）。
    </p>

    <VLoading v-if="loading" />
    <template v-else>
      <VEmpty v-if="items.length === 0" title="暂无远程卡片" :message="emptyHint">
        <template #actions>
          <RouterLink :to="{ name: 'BlogMeshDiscovery' }">
            <VButton type="primary" size="sm">去发现 / 连接</VButton>
          </RouterLink>
          <RouterLink :to="{ name: 'BlogMeshMy' }">
            <VButton size="sm">我的网格 · 同步</VButton>
          </RouterLink>
        </template>
      </VEmpty>
      <div v-else class="plugin-blog-mesh-peer-list">
        <div
          v-for="card in items"
          :key="card.metadata.name"
          class="plugin-blog-mesh-peer-row plugin-blog-mesh-remote-row"
        >
          <div class="plugin-blog-mesh-peer-row__main">
            <div class="plugin-blog-mesh-peer-row__title">
              <a
                class="plugin-blog-mesh-remote-title"
                :href="card.spec?.permalink || undefined"
                :class="{ 'plugin-blog-mesh-remote-title--disabled': !card.spec?.permalink }"
                target="_blank"
                rel="noopener noreferrer"
                @click="onTitleClick(card, $event)"
              >
                {{ card.spec?.title || '无标题' }}
              </a>
              <VTag v-if="card.spec?.stale" style="margin-left: 0.5rem">可能已下架</VTag>
            </div>
            <div class="plugin-blog-mesh-muted">
              {{ card.spec?.peerDisplayName || shortId(card.spec?.peerNodeId) }} ·
              {{ formatTime(card.spec?.publishedAt) }} · {{ statsLine(card) }}
            </div>
          </div>
          <div class="plugin-blog-mesh-actions-inline">
            <VButton size="sm" @click="openDetail(card, $event)">详情</VButton>
            <VButton
              size="sm"
              type="secondary"
              :disabled="!card.spec?.permalink"
              @click="openOriginal(card, $event)"
            >
              原文
            </VButton>
          </div>
        </div>
      </div>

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

    <VModal
      v-if="detailOpen && detailCard"
      :title="detailCard.spec?.title || '远程卡片详情'"
      :width="640"
      @close="closeDetail"
    >
      <div class="plugin-blog-mesh-detail">
        <img
          v-if="detailCard.spec?.cover"
          class="plugin-blog-mesh-detail__cover"
          :src="detailCard.spec.cover"
          alt=""
        />
        <dl class="plugin-blog-mesh-detail__meta">
          <div>
            <dt>来源站</dt>
            <dd>{{ detailCard.spec?.peerDisplayName || shortId(detailCard.spec?.peerNodeId) }}</dd>
          </div>
          <div>
            <dt>发布时间</dt>
            <dd>{{ formatTime(detailCard.spec?.publishedAt) }}</dd>
          </div>
          <div>
            <dt>更新时间</dt>
            <dd>{{ formatTime(detailCard.spec?.updatedAt) }}</dd>
          </div>
          <div>
            <dt>许可</dt>
            <dd>{{ detailCard.spec?.license || '—' }}</dd>
          </div>
          <div>
            <dt>浏览</dt>
            <dd>{{ formatStat(detailCard.spec?.visitCount) }}</dd>
          </div>
          <div>
            <dt>点赞</dt>
            <dd>{{ formatStat(detailCard.spec?.upvoteCount) }}</dd>
          </div>
          <div>
            <dt>评论</dt>
            <dd>{{ formatStat(detailCard.spec?.commentCount) }}</dd>
          </div>
        </dl>
        <p v-if="detailCard.spec?.summary" class="plugin-blog-mesh-detail__summary">
          {{ detailCard.spec.summary }}
        </p>
        <p v-if="detailCard.spec?.stale" class="plugin-blog-mesh-muted">
          对端最近一次同步已不再返回此文，可能已下架。
        </p>
        <p class="plugin-blog-mesh-muted">统计为上次同步时的快照；对端未提供时显示 —。</p>
      </div>
      <template #footer>
        <VSpace>
          <VButton type="default" @click="closeDetail">关闭</VButton>
          <VButton
            type="primary"
            :disabled="!detailCard.spec?.permalink"
            @click="openOriginal(detailCard)"
          >
            打开原文
          </VButton>
        </VSpace>
      </template>
    </VModal>
  </div>
</template>

<style scoped>
.plugin-blog-mesh-remote-row {
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease,
    box-shadow 0.15s ease;
}
.plugin-blog-mesh-remote-row:hover {
  border-color: color-mix(in srgb, var(--plugin-blog-mesh-accent, #4ccba0) 45%, var(--color-border, #e7e7e7));
  background: color-mix(in srgb, var(--plugin-blog-mesh-accent, #4ccba0) 6%, var(--color-bg, #fff));
  box-shadow: 0 1px 2px rgb(0 0 0 / 4%);
}
.plugin-blog-mesh-remote-title {
  color: var(--color-text, #1f1f1f);
  text-decoration: none;
  font-size: 0.9375rem;
  font-weight: 600;
  cursor: pointer;
  transition: color 0.15s ease;
}
.plugin-blog-mesh-remote-title:hover {
  color: var(--plugin-blog-mesh-accent, #4ccba0);
  text-decoration: none;
}
.plugin-blog-mesh-remote-title--disabled {
  color: var(--color-text, #1f1f1f);
  cursor: not-allowed;
  pointer-events: none;
}
.plugin-blog-mesh-remote-title--disabled:hover {
  color: var(--color-text, #1f1f1f);
}
.plugin-blog-mesh-detail__cover {
  display: block;
  width: 100%;
  max-height: 220px;
  object-fit: cover;
  border-radius: 6px;
  margin-bottom: 1rem;
}
.plugin-blog-mesh-detail__meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.65rem 1rem;
  margin: 0 0 1rem;
}
.plugin-blog-mesh-detail__meta dt {
  margin: 0;
  font-size: 12px;
  color: var(--color-text-secondary, #64748b);
}
.plugin-blog-mesh-detail__meta dd {
  margin: 0.15rem 0 0;
  font-size: 14px;
  word-break: break-all;
}
.plugin-blog-mesh-detail__summary {
  margin: 0 0 0.75rem;
  line-height: 1.6;
  white-space: pre-wrap;
}
</style>

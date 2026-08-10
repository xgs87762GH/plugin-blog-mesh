<script lang="ts" setup>
import { computed } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import { VCard, VPageHeader, VTabbar } from '@halo-dev/components'
import IconShareLine from '~icons/ri/share-line'

const route = useRoute()
const router = useRouter()

const tabs = [
  { id: 'BlogMeshMy', label: '我的网格' },
  { id: 'BlogMeshDiscovery', label: '发现' },
  { id: 'BlogMeshPosts', label: '远程卡片' },
  { id: 'BlogMeshAbout', label: '介绍' },
  { id: 'BlogMeshSettings', label: '协议与设置' },
]

const activeId = computed(() => (route.name as string) || 'BlogMeshMy')

function onTabChange(id: string | number) {
  if (String(id) === String(route.name)) return
  router.push({ name: String(id) })
}
</script>

<template>
  <div class="plugin-blog-mesh-root">
    <VPageHeader title="Blog Mesh">
      <template #icon>
        <IconShareLine />
      </template>
    </VPageHeader>

    <div class="plugin-blog-mesh-page">
      <VCard :body-class="['!p-0']">
        <div class="px-4 pt-3">
          <VTabbar
            :active-id="activeId"
            :items="tabs"
            type="pills"
            @update:active-id="onTabChange"
            @change="onTabChange"
          />
        </div>
        <div class="plugin-blog-mesh-panel plugin-blog-mesh-panel--flush-top">
          <RouterView />
        </div>
      </VCard>
    </div>
  </div>
</template>

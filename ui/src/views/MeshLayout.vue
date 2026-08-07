<script lang="ts" setup>
import { RouterLink, RouterView, useRoute } from 'vue-router'
import { computed } from 'vue'

const route = useRoute()
const active = computed(() => route.name as string)
</script>

<template>
  <div class="blog-mesh-layout">
    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div>
        <h1 class="text-xl font-medium">Blog Mesh</h1>
        <p class="text-sm text-gray-500">去中心化博客网格：发现、连接与元数据同步</p>
      </div>
      <nav class="flex gap-2 text-sm">
        <RouterLink
          :class="['px-3 py-1.5 rounded', active === 'BlogMeshMy' ? 'bg-gray-900 text-white' : 'bg-gray-100']"
          :to="{ name: 'BlogMeshMy' }"
        >
          我的网格
        </RouterLink>
        <RouterLink
          :class="[
            'px-3 py-1.5 rounded',
            active === 'BlogMeshDiscovery' ? 'bg-gray-900 text-white' : 'bg-gray-100',
          ]"
          :to="{ name: 'BlogMeshDiscovery' }"
        >
          发现
        </RouterLink>
        <RouterLink
          :class="[
            'px-3 py-1.5 rounded',
            active === 'BlogMeshSettings' ? 'bg-gray-900 text-white' : 'bg-gray-100',
          ]"
          :to="{ name: 'BlogMeshSettings' }"
        >
          协议与设置
        </RouterLink>
      </nav>
    </div>
    <RouterView />
  </div>
</template>

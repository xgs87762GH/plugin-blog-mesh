<script lang="ts" setup>
import { onMounted, reactive, ref } from 'vue'
import { Toast, VButton, VCard, VLoading, VSpace } from '@halo-dev/components'
import { meshConsoleApi, type MeshOverview } from '@/api/mesh-console'

const loading = ref(true)
const submitting = ref(false)
const overview = ref<MeshOverview | null>(null)
const agreed = ref(false)
const form = reactive({
  license: 'CC-BY-4.0',
  licenseUrl: '',
  exposeMode: 'PUBLIC_ONLY',
})

async function load() {
  loading.value = true
  try {
    overview.value = await meshConsoleApi.overview()
    agreed.value = !!overview.value?.node?.agreementAccepted
  } catch (e: unknown) {
    Toast.error('加载概览失败')
  } finally {
    loading.value = false
  }
}

async function accept() {
  if (!agreed.value) {
    Toast.warning('请先勾选同意知识共享协议')
    return
  }
  submitting.value = true
  try {
    await meshConsoleApi.acceptAgreement({
      license: form.license,
      licenseUrl: form.license === 'custom' ? form.licenseUrl : undefined,
      exposeMode: form.exposeMode,
    })
    Toast.success('已签署并启用网格')
    await load()
  } catch (e: unknown) {
    Toast.error('签署失败')
  } finally {
    submitting.value = false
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
    <VCard title="知识共享协议">
      <div class="space-y-3 text-sm leading-6 text-gray-700">
        <p>
          签署表示你同意将「按暴露范围选出的文章元数据与原文链接」按所选许可提供给其他 Blog Mesh
          节点索引与展示卡片；全文仍在本站，版权与授权以本站与所选 license 为准。插件作者不提供法律意见。
        </p>
        <p>
          默认许可：
          <a
            class="text-blue-600 underline"
            href="https://creativecommons.org/licenses/by/4.0/"
            target="_blank"
            rel="noreferrer"
          >
            CC BY 4.0
          </a>
        </p>
        <label class="flex items-center gap-2">
          <input v-model="agreed" type="checkbox" :disabled="overview?.node?.agreementAccepted" />
          我已阅读并同意上述协议
        </label>
        <div class="grid gap-3 md:grid-cols-2">
          <label class="flex flex-col gap-1">
            <span>许可</span>
            <select v-model="form.license" class="rounded border px-2 py-1.5">
              <option value="CC-BY-4.0">CC BY 4.0</option>
              <option value="CC-BY-SA-4.0">CC BY-SA 4.0</option>
              <option value="CC-BY-NC-4.0">CC BY-NC 4.0</option>
              <option value="CC0-1.0">CC0 1.0</option>
              <option value="custom">自定义</option>
            </select>
          </label>
          <label class="flex flex-col gap-1">
            <span>暴露范围</span>
            <select v-model="form.exposeMode" class="rounded border px-2 py-1.5">
              <option value="PUBLIC_ONLY">仅公开文章</option>
              <option value="ALL_PUBLISHED">全部已发布</option>
            </select>
          </label>
          <label v-if="form.license === 'custom'" class="flex flex-col gap-1 md:col-span-2">
            <span>自定义许可 URL</span>
            <input v-model="form.licenseUrl" class="rounded border px-2 py-1.5" />
          </label>
        </div>
        <VSpace>
          <VButton
            type="primary"
            :loading="submitting"
            :disabled="overview?.node?.agreementAccepted"
            @click="accept"
          >
            {{ overview?.node?.agreementAccepted ? '已签署' : '签署并启用' }}
          </VButton>
        </VSpace>
      </div>
    </VCard>

    <VCard v-if="overview?.node?.agreementAccepted" title="本站开放地址">
      <div class="space-y-2 text-sm">
        <div
          v-for="(url, key) in overview?.urls || {}"
          :key="key"
          class="flex flex-wrap items-center justify-between gap-2 rounded border px-3 py-2"
        >
          <div>
            <div class="font-medium">{{ key }}</div>
            <code class="break-all text-xs text-gray-600">{{ url }}</code>
          </div>
          <VButton size="sm" @click="copy(url)">复制</VButton>
        </div>
      </div>
    </VCard>
  </div>
</template>

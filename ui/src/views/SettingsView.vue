<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import {
  Toast,
  VAlert,
  VButton,
  VCard,
  VEmpty,
  VEntityField,
  VLoading,
  VSpace,
  VSwitch,
} from '@halo-dev/components'
import { meshConsoleApi, type MeshOverview } from '@/api/mesh-console'

const loading = ref(true)
const submitting = ref(false)
const overview = ref<MeshOverview | null>(null)
const agreed = ref(false)
const publicBaseUrl = ref('')
const form = reactive({
  license: 'CC-BY-4.0',
  licenseUrl: '',
  exposeMode: 'PUBLIC_ONLY',
})

const accepted = computed(() => !!overview.value?.node?.agreementAccepted)

const urlRows = computed(() => {
  const urls = overview.value?.urls || {}
  const labels: Record<string, string> = {
    node: '节点信息',
    health: '健康检查',
    posts: '文章元数据',
    peers: '已连接邻居',
    connections: '入站登记',
    feed: 'RSS Feed',
  }
  return Object.entries(urls).map(([key, url]) => ({
    key,
    label: labels[key] || key,
    url,
  }))
})

async function load() {
  loading.value = true
  try {
    overview.value = await meshConsoleApi.overview()
    agreed.value = !!overview.value?.node?.agreementAccepted
    publicBaseUrl.value = overview.value?.publicBaseUrl || overview.value?.node?.baseUrl || ''
  } catch {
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
  } catch {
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

async function togglePrivate(enabled: boolean) {
  try {
    await meshConsoleApi.updateSettings({ allowPrivateNetwork: enabled })
    Toast.success(enabled ? '已允许私网对端' : '已关闭私网对端')
    await load()
  } catch {
    Toast.error('更新失败')
  }
}

async function savePublicBaseUrl() {
  try {
    await meshConsoleApi.updateSettings({ publicBaseUrl: publicBaseUrl.value.trim() })
    Toast.success('已保存对外 baseUrl')
    await load()
  } catch {
    Toast.error('保存失败')
  }
}

onMounted(load)
</script>

<template>
  <VLoading v-if="loading" />
  <div v-else class="plugin-blog-mesh-section-gap">
    <VCard :title="accepted ? '协议状态' : '签署知识共享协议'">
      <VAlert
        v-if="accepted"
        type="success"
        :closable="false"
        title="已签署并启用"
        :description="`许可 ${overview?.node?.license || '—'} · 暴露 ${overview?.node?.exposeMode || '—'}`"
      />

      <div class="plugin-blog-mesh-section-gap" style="margin-top: 0.75rem">
        <p class="plugin-blog-mesh-muted">
          签署后，本站会按所选许可向其他 Blog Mesh 节点提供文章
          <strong>元数据与原文链接</strong>（不传全文）。对方仅可展示卡片并跳转回本站。默认许可
          <a
            class="plugin-blog-mesh-link"
            href="https://creativecommons.org/licenses/by/4.0/"
            target="_blank"
            rel="noreferrer"
          >
            CC BY 4.0
          </a>
          。插件作者不提供法律意见。
        </p>

        <template v-if="!accepted">
          <label class="plugin-blog-mesh-check">
            <input v-model="agreed" type="checkbox" />
            <span>我已阅读并同意上述协议</span>
          </label>

          <div class="plugin-blog-mesh-form-grid">
            <label class="plugin-blog-mesh-field">
              <span class="plugin-blog-mesh-field__label">许可</span>
              <select v-model="form.license">
                <option value="CC-BY-4.0">CC BY 4.0</option>
                <option value="CC-BY-SA-4.0">CC BY-SA 4.0</option>
                <option value="CC-BY-NC-4.0">CC BY-NC 4.0</option>
                <option value="CC0-1.0">CC0 1.0</option>
                <option value="custom">自定义</option>
              </select>
            </label>
            <label class="plugin-blog-mesh-field">
              <span class="plugin-blog-mesh-field__label">暴露范围</span>
              <select v-model="form.exposeMode">
                <option value="PUBLIC_ONLY">仅公开文章</option>
                <option value="ALL_PUBLISHED">全部已发布</option>
              </select>
            </label>
            <label v-if="form.license === 'custom'" class="plugin-blog-mesh-field plugin-blog-mesh-field--wide">
              <span class="plugin-blog-mesh-field__label">自定义许可 URL</span>
              <input v-model="form.licenseUrl" class="plugin-blog-mesh-input" placeholder="https://..." />
            </label>
          </div>

          <VSpace>
            <VButton type="primary" :loading="submitting" @click="accept">签署并启用</VButton>
          </VSpace>
        </template>
      </div>
    </VCard>

    <VCard v-if="accepted" title="联调与对外地址">
      <div class="plugin-blog-mesh-section-gap">
        <div class="plugin-blog-mesh-actions-inline">
          <VSwitch
            :model-value="!!overview?.allowPrivateNetwork"
            @update:model-value="togglePrivate"
          />
          <div>
            <div style="font-size: 0.875rem">允许私网 / Docker 对端</div>
            <p class="plugin-blog-mesh-muted">仅本地联调开启；生产环境请关闭。</p>
          </div>
        </div>

        <label class="plugin-blog-mesh-field">
          <span class="plugin-blog-mesh-field__label">对外宣告 baseUrl（可选）</span>
          <div class="plugin-blog-mesh-toolbar">
            <div class="plugin-blog-mesh-toolbar__grow">
              <input
                v-model="publicBaseUrl"
                class="plugin-blog-mesh-input"
                placeholder="例如 http://halo-b:8090"
              />
            </div>
            <VButton @click="savePublicBaseUrl">保存</VButton>
          </div>
          <p class="plugin-blog-mesh-muted">
            Halo 外部访问地址为空时建议填写，否则对端收到的本站 baseUrl 可能为空。
          </p>
        </label>

        <p class="plugin-blog-mesh-muted">
          同步/探活间隔、连接上限等高级参数在 Halo「插件 → Blog Mesh → 设置」中调整（已去掉与本页重复的协议项）。
          当前：同步 {{ overview?.syncIntervalMinutes ?? 30 }} 分钟 · 探活
          {{ overview?.healthIntervalMinutes ?? 10 }} 分钟。
        </p>
      </div>
    </VCard>

    <VCard v-if="accepted" title="本站开放地址">
      <VEmpty
        v-if="urlRows.length === 0"
        title="暂无地址"
        message="签署启用后会生成公开 API 与 Feed 地址。"
      />
      <div v-else>
        <div v-for="row in urlRows" :key="row.key" class="plugin-blog-mesh-url-row">
          <VEntityField :title="row.label">
            <template #description>
              <code class="plugin-blog-mesh-mono">{{ row.url }}</code>
            </template>
          </VEntityField>
          <VButton size="sm" @click="copy(row.url)">复制</VButton>
        </div>
      </div>
    </VCard>
  </div>
</template>

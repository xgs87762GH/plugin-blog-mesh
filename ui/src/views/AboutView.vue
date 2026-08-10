<script lang="ts" setup>
import { RouterLink } from 'vue-router'
import {
  VAlert,
  VCard,
  VDescription,
  VDescriptionItem,
  VEntity,
  VEntityContainer,
  VEntityField,
  VTag,
} from '@halo-dev/components'
</script>

<template>
  <div class="plugin-blog-mesh-section-gap">
    <VAlert
      type="info"
      title="Blog Mesh 是什么"
      description="去中心化博客网格：签署协议后手动连接对端，缓存对方文章元数据卡片；Gossip 只负责发现，不会自动建连。"
    />

    <VCard title="节点生命周期状态（三者互斥）">
      <VEntityContainer>
        <VEntity>
          <VEntityField title="discovered · 已发现">
            <template #description>
              Gossip 听说的站点，只在发现列表。不会同步文章，也不占用连接名额。列表项可「连接」或「屏蔽」。
            </template>
            <template #extra>
              <VTag>发现</VTag>
            </template>
          </VEntityField>
        </VEntity>
        <VEntity>
          <VEntityField title="connected · 已连接">
            <template #description>
              手动连接成功。会定时同步文章、参与 Gossip、探活。占用「最大连接数」名额。可在「我的网格」点「同步」立即拉文章并发现；在「发现」点「立即刷新发现」。
            </template>
            <template #extra>
              <VTag theme="primary">连接</VTag>
            </template>
          </VEntityField>
        </VEntity>
        <VEntity>
          <VEntityField title="blocked · 已屏蔽">
            <template #description>
              人工拉黑。保留节点记录但删除连接与缓存文章；不可再连，直到取消屏蔽。不占连接名额。
            </template>
            <template #extra>
              <VTag theme="danger">屏蔽</VTag>
            </template>
          </VEntityField>
        </VEntity>
      </VEntityContainer>
    </VCard>

    <VCard title="亚健康不是第四种状态">
      <p class="plugin-blog-mesh-muted">
        探活失败会累加失败次数（注解 fail-count），状态仍保持
        <strong>connected</strong>。列表里会标「亚健康」。连续失败达到阈值后
        <strong>软降级</strong>为 discovered（断开并清卡片，保留节点）。因探活降级的节点超过保留天数（默认
        30 天）会硬删除；也可在发现页手动「删除」。
      </p>
      <p class="plugin-blog-mesh-muted" style="margin-top: 0.75rem">
        旧数据里的 <code>degraded</code> 会在下次探活时归一为 <code>connected</code>。
      </p>
    </VCard>

    <VCard title="连接上限怎么算">
      <VDescription>
        <VDescriptionItem label="计入">connected（含旧 degraded）</VDescriptionItem>
        <VDescriptionItem label="不计入">discovered / blocked / 已硬删</VDescriptionItem>
        <VDescriptionItem label="设置项">maxConnectPeers（默认 200）</VDescriptionItem>
      </VDescription>
      <p class="plugin-blog-mesh-muted" style="margin-top: 0.75rem">
        发现列表上限（discoveryMaxPeers）是另一回事：只限制听说过的节点数量，不等于连接数。
      </p>
    </VCard>

    <VCard title="常用操作">
      <VDescription>
        <VDescriptionItem label="连接">发现页或我的网格输入 URL → 变成 connected</VDescriptionItem>
        <VDescriptionItem label="断开">回到 discovered，删卡片与连接，保留节点</VDescriptionItem>
        <VDescriptionItem label="删除">彻底移除节点记录（发现页 / 已屏蔽）</VDescriptionItem>
        <VDescriptionItem label="屏蔽">变成 blocked，删卡片与连接，禁止再连</VDescriptionItem>
        <VDescriptionItem label="取消屏蔽">回到 discovered，可再次手动连接</VDescriptionItem>
      </VDescription>
      <div style="margin-top: 1rem">
        <RouterLink :to="{ name: 'BlogMeshSettings' }" class="plugin-blog-mesh-link">
          去协议与设置调整上限与探活阈值 →
        </RouterLink>
      </div>
    </VCard>
  </div>
</template>

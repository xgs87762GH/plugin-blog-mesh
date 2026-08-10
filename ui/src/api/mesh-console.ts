const CONSOLE_API = '/apis/console.api.blogmesh.halo.run/v1alpha1'

export type MeshSettings = {
  agreementAccepted?: boolean
  acceptedAt?: string
  agreementVersion?: string
  license?: string
  licenseUrl?: string
  exposeMode?: string
  meshEnabled?: boolean
  syncIntervalMinutes?: number
  healthIntervalMinutes?: number
  discoveryMaxPeers?: number
  peerHealthFailDeleteThreshold?: number
  maxConnectPeers?: number
  allowPrivateNetwork?: boolean
  publicBaseUrl?: string
}

export type NodeInfo = {
  siteName?: string
  baseUrl?: string
  nodeId?: string
  pluginVersion?: string
  protocolVersion?: string
  exposeMode?: string
  license?: string
  licenseUrl?: string
  agreementAccepted?: boolean
  meshEnabled?: boolean
  postCount?: number
}

export type MeshOverview = {
  node: NodeInfo
  urls: Record<string, string>
  allowPrivateNetwork?: boolean
  discoveryMaxPeers?: number
  peerHealthFailDeleteThreshold?: number
  peerUnhealthyRetainDays?: number
  maxConnectPeers?: number
  syncIntervalMinutes?: number
  healthIntervalMinutes?: number
  activeConnectionCount?: number
  publicBaseUrl?: string
  remotePostCount?: number
}

export type MeshPeer = {
  apiVersion?: string
  kind?: string
  metadata: {
    name: string
    annotations?: Record<string, string>
  }
  spec?: {
    baseUrl?: string
    nodeId?: string
    displayName?: string
    status?: string
    source?: string
    lastHealthAt?: string
    lastError?: string
    protocolVersion?: string
  }
}

export type MeshConnection = {
  metadata: { name: string }
  spec?: {
    peerName?: string
    peerNodeId?: string
    displayEnabled?: boolean
    lastSyncAt?: string
    inboundAck?: boolean
  }
}

export type InboundConnection = {
  metadata: { name: string }
  spec?: {
    remoteNodeId?: string
    remoteBaseUrl?: string
    remoteSiteName?: string
    firstSeenAt?: string
    lastSeenAt?: string
    userAgent?: string
  }
}

export type RemotePostCard = {
  metadata: { name: string }
  spec?: {
    peerNodeId?: string
    peerDisplayName?: string
    title?: string
    summary?: string
    cover?: string
    permalink?: string
    publishedAt?: string
    updatedAt?: string
    license?: string
    stale?: boolean
    visitCount?: number | null
    upvoteCount?: number | null
    commentCount?: number | null
  }
}

export type PageResult<T> = {
  items: T[]
  page: number
  size: number
  total: number
}

export const FAIL_COUNT_ANNO = 'blogmesh.halo.run/fail-count'

export function peerFailCount(peer: MeshPeer): number {
  const raw = peer.metadata?.annotations?.[FAIL_COUNT_ANNO]
  if (!raw) return 0
  const n = Number.parseInt(raw, 10)
  return Number.isFinite(n) ? n : 0
}

export function isActiveConnection(status?: string): boolean {
  return status === 'connected' || status === 'degraded' || status === 'offline'
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const { axiosInstance } = await import('@halo-dev/api-client')
  const response = await axiosInstance.request<T>({
    method,
    url: `${CONSOLE_API}${path}`,
    data: body,
  })
  return response.data
}

export const meshConsoleApi = {
  acceptAgreement(body: {
    license?: string
    licenseUrl?: string
    exposeMode?: string
  }) {
    return request<MeshSettings>('POST', '/agreement/accept', body)
  },
  updateSettings(body: {
    meshEnabled?: boolean
    exposeMode?: string
    syncIntervalMinutes?: number
    healthIntervalMinutes?: number
    discoveryMaxPeers?: number
    peerHealthFailDeleteThreshold?: number
    maxConnectPeers?: number
    allowPrivateNetwork?: boolean
    publicBaseUrl?: string
  }) {
    return request<MeshSettings>('PUT', '/settings/mesh', body)
  },
  overview() {
    return request<MeshOverview>('GET', '/overview')
  },
  listPeers() {
    return request<MeshPeer[]>('GET', '/peers')
  },
  connect(baseUrl: string) {
    return request<MeshConnection>('POST', '/peers/connect', { baseUrl })
  },
  syncPeer(name: string) {
    return request<void>('POST', `/peers/${encodeURIComponent(name)}/sync`)
  },
  refreshDiscovery() {
    return request<{ created: number; queriedPeers: number }>('POST', '/discovery/refresh')
  },
  disconnect(name: string) {
    return request<void>('POST', `/peers/${encodeURIComponent(name)}/disconnect`)
  },
  blockPeer(name: string) {
    return request<MeshPeer>('POST', `/peers/${encodeURIComponent(name)}/block`)
  },
  unblockPeer(name: string) {
    return request<MeshPeer>('POST', `/peers/${encodeURIComponent(name)}/unblock`)
  },
  deletePeer(name: string) {
    return request<void>('DELETE', `/peers/${encodeURIComponent(name)}`)
  },
  listConnections() {
    return request<MeshConnection[]>('GET', '/connections')
  },
  patchConnection(name: string, displayEnabled: boolean) {
    return request<MeshConnection>('PATCH', `/connections/${encodeURIComponent(name)}`, {
      displayEnabled,
    })
  },
  listInbounds() {
    return request<InboundConnection[]>('GET', '/inbounds')
  },
  listRemotePosts(params?: { page?: number; size?: number }) {
    const page = params?.page ?? 1
    const size = params?.size ?? 20
    return request<PageResult<RemotePostCard>>(
      'GET',
      `/remote-posts?page=${encodeURIComponent(page)}&size=${encodeURIComponent(size)}`,
    )
  },
}

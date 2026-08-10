import { definePlugin } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import RiShareLine from '~icons/ri/share-line'
import MeshLayout from './views/MeshLayout.vue'
import SettingsView from './views/SettingsView.vue'
import DiscoveryView from './views/DiscoveryView.vue'
import MyMeshView from './views/MyMeshView.vue'
import RemotePostsView from './views/RemotePostsView.vue'
import AboutView from './views/AboutView.vue'
import './styles/plugin-blog-mesh.css'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/blog-mesh',
        name: 'BlogMeshRoot',
        component: MeshLayout,
        redirect: { name: 'BlogMeshMy' },
        meta: {
          searchable: true,
          permissions: ['*'],
          menu: {
            name: 'Blog Mesh',
            group: 'content',
            icon: markRaw(RiShareLine),
            priority: 40,
          },
        },
        children: [
          {
            path: '',
            name: 'BlogMeshMy',
            component: MyMeshView,
            meta: { title: '我的网格', searchable: true },
          },
          {
            path: 'discovery',
            name: 'BlogMeshDiscovery',
            component: DiscoveryView,
            meta: { title: '发现', searchable: true },
          },
          {
            path: 'posts',
            name: 'BlogMeshPosts',
            component: RemotePostsView,
            meta: { title: '远程卡片', searchable: true },
          },
          {
            path: 'about',
            name: 'BlogMeshAbout',
            component: AboutView,
            meta: { title: '介绍', searchable: true },
          },
          {
            path: 'settings',
            name: 'BlogMeshSettings',
            component: SettingsView,
            meta: { title: '协议与设置', searchable: true },
          },
        ],
      },
    },
  ],
})

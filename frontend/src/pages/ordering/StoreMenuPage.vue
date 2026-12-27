<script setup lang="ts">
import {
  AccountBar,
  StoreMenuView,
  useOrderingLabels,
  type OrderingRoute,
} from '@/features/ordering'
import { QbState } from '@/shared/ui'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const storeIdSchema = z.coerce.number().int().positive()

const route = useRoute()
const router = useRouter()
const labels = useOrderingLabels()

const storeId = computed<number | null>(() => {
  const parsed = storeIdSchema.safeParse(route.params.id)
  return parsed.success ? parsed.data : null
})

function handleNavigate(target: OrderingRoute): void {
  switch (target.name) {
    case 'home':
      void router.push({ name: 'home' })
      break
    case 'store':
      if (target.storeId !== storeId.value) {
        void router.push({ name: 'store', params: { id: String(target.storeId) } })
      }
      break
    case 'checkout':
      void router.push({ name: 'checkout', query: { storeId: String(target.storeId) } })
      break
    case 'pay':
      void router.push({ name: 'pay', params: { orderId: String(target.orderId) } })
      break
    case 'orders':
      void router.push({ name: 'orders' })
      break
  }
}
</script>

<template>
  <div class="qb-page">
    <nav class="mb-4 flex items-center gap-4 text-sm">
      <RouterLink
        to="/"
        class="font-medium hover:underline"
        active-class="text-[var(--ui-primary)] underline"
      >
        {{ labels.navHome }}
      </RouterLink>
      <RouterLink
        to="/orders"
        class="font-medium hover:underline"
        active-class="text-[var(--ui-primary)] underline"
      >
        {{ labels.navOrders }}
      </RouterLink>
    </nav>

    <StoreMenuView v-if="storeId !== null" :store-id="storeId" @navigate="handleNavigate" />
    <template v-else>
      <AccountBar class="mb-4" />
      <QbState
        kind="empty"
        :title="labels.storeNotFoundTitle"
        :description="labels.storeNotFoundDescription"
        :action-label="labels.backToHome"
        @action="router.push({ name: 'home' })"
      />
    </template>
  </div>
</template>

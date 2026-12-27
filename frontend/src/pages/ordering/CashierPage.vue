<script setup lang="ts">
import { AccountBar, CashierView, useOrderingLabels, type OrderingRoute } from '@/features/ordering'
import { QbState } from '@/shared/ui'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const orderIdSchema = z.coerce.number().int().positive()

const route = useRoute()
const router = useRouter()
const labels = useOrderingLabels()

const orderId = computed<number | null>(() => {
  const parsed = orderIdSchema.safeParse(route.params.orderId)
  return parsed.success ? parsed.data : null
})

function handleNavigate(target: OrderingRoute): void {
  switch (target.name) {
    case 'home':
      void router.push({ name: 'home' })
      break
    case 'store':
      void router.push({ name: 'store', params: { id: String(target.storeId) } })
      break
    case 'checkout':
      void router.push({ name: 'checkout', query: { storeId: String(target.storeId) } })
      break
    case 'pay':
      if (target.orderId !== orderId.value) {
        void router.push({ name: 'pay', params: { orderId: String(target.orderId) } })
      }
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

    <AccountBar class="mb-3" />

    <CashierView v-if="orderId !== null" :order-id="orderId" @navigate="handleNavigate" />
    <QbState
      v-else
      kind="empty"
      :title="labels.orderNotFoundTitle"
      :description="labels.orderNotFoundDescription"
      :action-label="labels.viewOrders"
      @action="router.push({ name: 'orders' })"
    />
  </div>
</template>

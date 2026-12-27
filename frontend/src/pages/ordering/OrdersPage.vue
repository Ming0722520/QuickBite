<script setup lang="ts">
import {
  AccountBar,
  OrdersView,
  ORDER_STATUS_VALUES,
  useOrderingLabels,
  type OrderingRoute,
} from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

type OrderStatus = (typeof ORDER_STATUS_VALUES)[number]

const statusSchema = z.enum(ORDER_STATUS_VALUES)

const route = useRoute()
const router = useRouter()
const labels = useOrderingLabels()

const status = computed<OrderStatus | undefined>(() => {
  const parsed = statusSchema.safeParse(route.query.status)
  return parsed.success ? parsed.data : undefined
})

function updateStatus(next: OrderStatus | undefined): void {
  void router.replace({ name: 'orders', query: next ? { status: next } : {} })
}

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
      void router.push({ name: 'pay', params: { orderId: String(target.orderId) } })
      break
    case 'orders':
      if (target.status !== status.value) {
        void router.replace({
          name: 'orders',
          query: target.status ? { status: target.status } : {},
        })
      }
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

    <OrdersView :status="status" @update:status="updateStatus" @navigate="handleNavigate" />
  </div>
</template>

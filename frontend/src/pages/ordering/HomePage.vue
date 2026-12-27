<script setup lang="ts">
import {
  StoreSearchView,
  useOrderingLabels,
  type OrderingRoute,
  type StoreFilters,
} from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { z } from 'zod'

const homeQuerySchema = z.object({
  city: z.string().max(60),
  keyword: z.string().max(80),
})

const route = useRoute()
const router = useRouter()
const labels = useOrderingLabels()

const filters = computed<StoreFilters>(() => {
  const city = typeof route.query.city === 'string' ? route.query.city.slice(0, 60) : ''
  const keyword = typeof route.query.keyword === 'string' ? route.query.keyword.slice(0, 80) : ''
  return homeQuerySchema.parse({ city, keyword })
})

function applyFilters(next: StoreFilters): void {
  const query: LocationQueryRaw = {}
  if (next.city) query.city = next.city
  if (next.keyword) query.keyword = next.keyword
  void router.replace({ name: 'home', query })
}

function handleNavigate(target: OrderingRoute): void {
  switch (target.name) {
    case 'store':
      void router.push({ name: 'store', params: { id: String(target.storeId) } })
      break
    case 'orders':
      void router.push({ name: 'orders' })
      break
    case 'home':
      void router.push({ name: 'home' })
      break
    default:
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

    <StoreSearchView
      :city="filters.city"
      :keyword="filters.keyword"
      @update:filters="applyFilters"
      @navigate="handleNavigate"
    />
  </div>
</template>

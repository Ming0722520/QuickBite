<script setup lang="ts">
import { StoreSearchView, type OrderingRoute, type StoreFilters } from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { z } from 'zod'
import { useOrderingNavigate } from './navigation'

const searchQuerySchema = z.object({
  city: z.string().max(60),
  keyword: z.string().max(80),
})

const route = useRoute()
const router = useRouter()
const { navigate } = useOrderingNavigate()

const filters = computed<StoreFilters>(() => {
  const city = typeof route.query.city === 'string' ? route.query.city.slice(0, 60) : ''
  const keyword = typeof route.query.keyword === 'string' ? route.query.keyword.slice(0, 80) : ''
  return searchQuerySchema.parse({ city, keyword })
})

function applyFilters(next: StoreFilters): void {
  const query: LocationQueryRaw = {}
  if (next.city) query.city = next.city
  if (next.keyword) query.keyword = next.keyword
  void router.replace({ name: 'stores', query })
}

function handleNavigate(target: OrderingRoute): void {
  if (target.name === 'stores') return
  navigate(target)
}
</script>

<template>
  <div class="qb-page">
    <StoreSearchView
      :city="filters.city"
      :keyword="filters.keyword"
      @update:filters="applyFilters"
      @navigate="handleNavigate"
    />
  </div>
</template>

<script setup lang="ts">
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Input } from '@ui-sdk/vue/input'
import { computed, ref, useId, watch } from 'vue'
import { errorText } from './errors'
import { interpolate } from './format'
import { useOrderingLabels } from './labels'
import type { OrderingRoute, StoreFilters } from './navigation'
import { useStoreSearchQuery } from './queries'

const props = defineProps<StoreFilters>()
const emit = defineEmits<{
  navigate: [route: OrderingRoute]
  'update:filters': [filters: StoreFilters]
}>()

const labels = useOrderingLabels()
const id = useId()
const cityDraft = ref(props.city)
const keywordDraft = ref(props.keyword)

watch(
  () => props.city,
  (value) => {
    cityDraft.value = value
  },
)
watch(
  () => props.keyword,
  (value) => {
    keywordDraft.value = value
  },
)

const { data, isPending, isError, error, refetch } = useStoreSearchQuery(
  () => props.city,
  () => props.keyword,
)

const stores = computed(() => data.value?.stores ?? [])
const cityOptions = computed(() => {
  const cities = data.value?.cities ?? []
  if (cityDraft.value && !cities.includes(cityDraft.value)) {
    return [cityDraft.value, ...cities]
  }
  return cities
})
const hasActiveFilters = computed(() => props.city !== '' || props.keyword !== '')

function submit(): void {
  emit('update:filters', { city: cityDraft.value.trim(), keyword: keywordDraft.value.trim() })
}

function clearFilters(): void {
  cityDraft.value = ''
  keywordDraft.value = ''
  emit('update:filters', { city: '', keyword: '' })
}
</script>

<template>
  <section class="flex flex-col gap-6">
    <div class="qb-card">
      <h1 class="text-2xl font-semibold">{{ labels.homeHeroTitle }}</h1>
      <p class="mt-2 max-w-2xl text-sm text-[#52675c]">{{ labels.homeHeroSubtitle }}</p>

      <form class="mt-5 flex flex-col gap-3 sm:flex-row sm:items-end" @submit.prevent="submit">
        <div class="flex min-w-0 flex-1 flex-col gap-1">
          <label :for="`${id}-keyword`" class="text-sm font-medium">
            {{ labels.searchLabel }}
          </label>
          <Input
            :id="`${id}-keyword`"
            v-model="keywordDraft"
            type="search"
            :placeholder="labels.searchPlaceholder"
          />
        </div>

        <div class="flex flex-col gap-1 sm:w-48">
          <label :for="`${id}-city`" class="text-sm font-medium">{{ labels.cityLabel }}</label>
          <select
            :id="`${id}-city`"
            v-model="cityDraft"
            class="h-10 rounded-[var(--ui-radius)] border border-[var(--ui-input)] bg-white px-3 text-sm"
          >
            <option value="">{{ labels.allCities }}</option>
            <option v-for="city in cityOptions" :key="city" :value="city">{{ city }}</option>
          </select>
        </div>

        <div class="flex gap-2">
          <Button type="submit" data-variant="solid">{{ labels.searchAction }}</Button>
          <Button
            v-if="hasActiveFilters || cityDraft || keywordDraft"
            type="button"
            data-variant="outline"
            @click="clearFilters"
          >
            {{ labels.clearFilters }}
          </Button>
        </div>
      </form>
    </div>

    <p v-if="isPending" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

    <QbState
      v-else-if="isError"
      kind="error"
      :title="labels.errorTitle"
      :description="errorText(error, labels)"
      :action-label="labels.retry"
      @action="refetch()"
    />

    <template v-else>
      <p class="text-sm text-[#52675c]" role="status">
        {{ interpolate(labels.storesResultCount, { count: stores.length }) }}
      </p>

      <QbState
        v-if="stores.length === 0"
        kind="empty"
        :title="labels.noStoresTitle"
        :description="labels.noStoresDescription"
        :action-label="labels.clearFilters"
        @action="clearFilters"
      />

      <div v-else class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <article v-for="store in stores" :key="store.storeId" class="qb-card flex flex-col gap-3">
          <div class="flex items-start justify-between gap-2">
            <h2 class="text-lg font-semibold">{{ store.name }}</h2>
            <div class="flex shrink-0 flex-wrap justify-end gap-1">
              <QbBadge v-if="store.cuisineType" tone="neutral">{{ store.cuisineType }}</QbBadge>
              <QbBadge :tone="store.isOpen ? 'success' : 'neutral'">
                {{ store.isOpen ? labels.storeOpen : labels.storeClosedNow }}
              </QbBadge>
            </div>
          </div>

          <p v-if="store.description" class="text-sm text-[#52675c]">{{ store.description }}</p>

          <dl class="grid gap-1 text-sm text-[#52675c]">
            <div class="flex gap-2">
              <dt class="font-medium text-[var(--ui-foreground)]">{{ labels.menuAddress }}:</dt>
              <dd>{{ store.address }}, {{ store.city }}</dd>
            </div>
            <div class="flex gap-2">
              <dt class="font-medium text-[var(--ui-foreground)]">{{ labels.menuHours }}:</dt>
              <dd>{{ store.openingHours }}</dd>
            </div>
          </dl>

          <p v-if="store.matchedDishes.length > 0" class="text-sm text-[#1f7a5c]">
            {{ interpolate(labels.matchedDishes, { dishes: store.matchedDishes.join(', ') }) }}
          </p>

          <div class="mt-auto flex items-center justify-between gap-3 pt-1">
            <span class="text-xs text-[#52675c]">
              {{ interpolate(labels.availableDishes, { count: store.availableDishCount }) }}
            </span>
            <Button
              type="button"
              data-variant="solid"
              @click="emit('navigate', { name: 'store', storeId: store.storeId })"
            >
              {{ labels.viewMenu }}
            </Button>
          </div>
        </article>
      </div>
    </template>
  </section>
</template>

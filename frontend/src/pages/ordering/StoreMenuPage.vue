<script setup lang="ts">
import { useCurrentUserQuery } from '@/features/auth'
import { StoreMenuView, useOrderingLabels } from '@/features/ordering'
import { QbState } from '@/shared/ui'
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { z } from 'zod'
import { useOrderingNavigate } from './navigation'

const storeIdSchema = z.coerce.number().int().positive()

const route = useRoute()
const labels = useOrderingLabels()
const { navigate, openSignIn } = useOrderingNavigate()

const storeId = computed<number | null>(() => {
  const parsed = storeIdSchema.safeParse(route.params.id)
  return parsed.success ? parsed.data : null
})

const userQuery = useCurrentUserQuery()
const user = computed(() => userQuery.data.value ?? null)
const signedIn = computed(() => user.value !== null)
const isCustomer = computed(() => user.value?.role === 'CUSTOMER')
</script>

<template>
  <div class="qb-page">
    <p v-if="userQuery.isPending.value" class="text-sm text-[#52675c]" role="status">
      {{ labels.loading }}
    </p>
    <StoreMenuView
      v-else-if="storeId !== null"
      :store-id="storeId"
      :signed-in="signedIn"
      :is-customer="isCustomer"
      @navigate="navigate"
      @sign-in="openSignIn(route.fullPath)"
    />
    <QbState
      v-else
      kind="empty"
      :title="labels.storeNotFoundTitle"
      :description="labels.storeNotFoundDescription"
      :action-label="labels.backToHome"
      @action="navigate({ name: 'stores' })"
    />
  </div>
</template>

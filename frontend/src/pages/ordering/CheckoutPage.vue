<script setup lang="ts">
import { useCurrentUserQuery } from '@/features/auth'
import { CheckoutView, useOrderingLabels } from '@/features/ordering'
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
  const parsed = storeIdSchema.safeParse(route.query.storeId)
  return parsed.success ? parsed.data : null
})

const userQuery = useCurrentUserQuery()
const user = computed(() => userQuery.data.value ?? null)
const isCustomer = computed(() => user.value?.role === 'CUSTOMER')
</script>

<template>
  <div class="qb-page">
    <p v-if="userQuery.isPending.value" class="text-sm text-[#52675c]" role="status">
      {{ labels.loading }}
    </p>
    <QbState
      v-else-if="storeId === null"
      kind="empty"
      :title="labels.missingStoreTitle"
      :description="labels.missingStoreDescription"
      :action-label="labels.backToHome"
      @action="navigate({ name: 'stores' })"
    />
    <QbState
      v-else-if="!user"
      kind="forbidden"
      :title="labels.signInTitle"
      :description="labels.signInDescription"
      :action-label="labels.signInAction"
      @action="openSignIn(route.fullPath)"
    />
    <QbState
      v-else-if="!isCustomer"
      kind="forbidden"
      :title="labels.customerOnlyTitle"
      :description="labels.customerOnlyDescription"
    />
    <CheckoutView v-else :store-id="storeId" @navigate="navigate" />
  </div>
</template>

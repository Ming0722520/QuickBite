<script setup lang="ts">
import { useCurrentUserQuery } from '@/features/auth'
import { CashierView, useOrderingLabels } from '@/features/ordering'
import { QbState } from '@/shared/ui'
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { z } from 'zod'
import { useOrderingNavigate } from './navigation'

const orderIdSchema = z.coerce.number().int().positive()

const route = useRoute()
const labels = useOrderingLabels()
const { navigate, openSignIn } = useOrderingNavigate()

const orderId = computed<number | null>(() => {
  const parsed = orderIdSchema.safeParse(route.params.orderId)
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
      v-else-if="orderId === null"
      kind="empty"
      :title="labels.orderNotFoundTitle"
      :description="labels.orderNotFoundDescription"
      :action-label="labels.viewOrders"
      @action="navigate({ name: 'orders' })"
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
    <CashierView v-else :order-id="orderId" @navigate="navigate" />
  </div>
</template>

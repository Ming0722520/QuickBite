<script setup lang="ts">
import { ReviewForm } from '@/features/reviews'
import { OrderTrackingWorkbench, trackingQueryKeys } from '@/features/tracking'
import { useQueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const orderIdSchema = z.coerce.number().int().positive()

const orderId = computed<number | null>(() => {
  const result = orderIdSchema.safeParse(route.params.id)
  return result.success ? result.data : null
})

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function refreshTracking(): void {
  if (orderId.value === null) return
  void queryClient.invalidateQueries({ queryKey: trackingQueryKeys.forOrder(orderId.value) })
}
</script>

<template>
  <div class="qb-page">
    <OrderTrackingWorkbench :order-id="orderId" @sign-in="openSignIn">
      <template #review="{ snapshot }">
        <ReviewForm
          v-if="orderId !== null"
          :order-id="orderId"
          :can-review="snapshot.canReview"
          :review-submitted="snapshot.reviewSubmitted"
          @submitted="refreshTracking"
          @sign-in="openSignIn"
        />
      </template>
    </OrderTrackingWorkbench>
  </div>
</template>

<script setup lang="ts">
import { CustomerOrdersList, customerOrderLabels } from '@/features/customer-orders'
import { useCancelOrderMutation } from '@/features/ordering'
import { locale } from '@/shared/i18n'
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const cancelMutation = useCancelOrderMutation()
const cancellingOrderId = ref<number | null>(null)
const cancelError = ref('')

function openOrder(orderId: number): void {
  void router.push(`/orders/${orderId}`)
}

function payOrder(orderId: number): void {
  void router.push({ name: 'pay', params: { orderId: String(orderId) } })
}

async function cancelOrder(orderId: number): Promise<void> {
  if (cancellingOrderId.value !== null) return
  cancelError.value = ''
  cancellingOrderId.value = orderId
  try {
    await cancelMutation.mutateAsync(orderId)
  } catch {
    cancelError.value = customerOrderLabels[locale.value].cancelFailed
  } finally {
    cancellingOrderId.value = null
  }
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <p
      v-if="cancelError"
      class="mb-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700"
      role="alert"
    >
      {{ cancelError }}
    </p>
    <CustomerOrdersList
      :cancelling-order-id="cancellingOrderId"
      @open-order="openOrder"
      @pay-order="payOrder"
      @cancel-order="cancelOrder"
      @sign-in="openSignIn"
    />
  </div>
</template>

<script setup lang="ts">
import type { PayOrderRequestPaymentMethod } from '@/shared/api/generated/models'
import { locale } from '@/shared/i18n'
import { QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed, ref, watch } from 'vue'
import { useCancelOrderMutation, usePayOrderMutation } from './commands'
import CustomerOnlyGate from './CustomerOnlyGate.vue'
import { errorText, isNotFound } from './errors'
import { formatDateTime, formatMoney, interpolate } from './format'
import { useOrderingLabels } from './labels'
import type { OrderingRoute } from './navigation'
import OrderStatusBadge from './OrderStatusBadge.vue'
import { useOrderQuery, useSessionQuery } from './queries'
import { orderStatusText, paymentMethodText } from './status'

const props = defineProps<{ orderId: number }>()
const emit = defineEmits<{ navigate: [route: OrderingRoute] }>()
const labels = useOrderingLabels()

const session = useSessionQuery()
const isCustomer = computed(() => session.data.value?.role === 'CUSTOMER')

const orderQuery = useOrderQuery(
  () => props.orderId,
  () => isCustomer.value,
)
const order = computed(() => orderQuery.data.value ?? null)
const isPending = computed(() => orderQuery.isPending.value)
const isError = computed(() => orderQuery.isError.value)
const error = computed(() => orderQuery.error.value)
const orderNotFound = computed(() => isNotFound(error.value))
function retry(): void {
  void orderQuery.refetch()
}

const paymentMethod = ref<PayOrderRequestPaymentMethod>('CARD')
const paymentMethods = computed<
  { value: PayOrderRequestPaymentMethod; title: string; hint: string }[]
>(() => [
  { value: 'CARD', title: labels.value.payCard, hint: labels.value.payCardHint },
  { value: 'WALLET', title: labels.value.payWallet, hint: labels.value.payWalletHint },
  { value: 'CASH', title: labels.value.payCash, hint: labels.value.payCashHint },
])

const errorMessage = ref('')
const cancelArmed = ref(false)

const { mutateAsync: pay, isPending: payPending } = usePayOrderMutation()
const { mutateAsync: cancelOrder, isPending: cancelPending } = useCancelOrderMutation()

const isPendingPayment = computed(() => order.value?.status === 'PENDING_PAYMENT')
const isPaid = computed(
  () =>
    order.value !== null &&
    ['PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED'].includes(order.value.status),
)
const isCancelled = computed(() => order.value?.status === 'CANCELLED')

async function handlePay(): Promise<void> {
  if (!order.value || payPending.value) return
  errorMessage.value = ''
  try {
    await pay({ orderId: order.value.orderId, paymentMethod: paymentMethod.value })
    cancelArmed.value = false
  } catch (caught) {
    errorMessage.value = errorText(caught, labels.value)
  }
}

async function handleCancel(): Promise<void> {
  if (!order.value || cancelPending.value) return
  errorMessage.value = ''
  if (!cancelArmed.value) {
    cancelArmed.value = true
    return
  }
  try {
    await cancelOrder(order.value.orderId)
    cancelArmed.value = false
  } catch (caught) {
    cancelArmed.value = false
    errorMessage.value = errorText(caught, labels.value)
  }
}

watch(
  () => props.orderId,
  () => {
    errorMessage.value = ''
    cancelArmed.value = false
    paymentMethod.value = 'CARD'
  },
)

watch(
  () => order.value?.status,
  (status) => {
    if (status && status !== 'PENDING_PAYMENT') cancelArmed.value = false
  },
)
</script>

<template>
  <section class="flex flex-col gap-5">
    <header class="flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 class="text-2xl font-semibold">{{ labels.cashierTitle }}</h1>
        <p class="mt-1 text-sm text-[#52675c]">{{ labels.cashierSubtitle }}</p>
      </div>
      <Button type="button" data-variant="outline" @click="emit('navigate', { name: 'orders' })">
        {{ labels.viewOrders }}
      </Button>
    </header>

    <CustomerOnlyGate>
      <p v-if="isPending" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

      <QbState
        v-else-if="isError"
        kind="error"
        :title="orderNotFound ? labels.orderNotFoundTitle : labels.errorTitle"
        :description="orderNotFound ? labels.orderNotFoundDescription : errorText(error, labels)"
        :action-label="orderNotFound ? labels.viewOrders : labels.retry"
        @action="orderNotFound ? emit('navigate', { name: 'orders' }) : retry()"
      />

      <template v-else-if="order">
        <div class="flex flex-wrap items-center gap-3">
          <h2 class="text-xl font-semibold">
            {{ interpolate(labels.cashierOrderNumber, { id: order.orderId }) }}
          </h2>
          <OrderStatusBadge :status="order.status" />
          <span class="text-sm text-[#52675c]">
            {{ labels.cashierOrderTime }}: {{ formatDateTime(order.createdAt, locale) }}
          </span>
        </div>

        <div class="grid gap-5 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
          <div class="flex flex-col gap-5">
            <section class="qb-card flex flex-col gap-3">
              <h2 class="text-lg font-semibold">{{ order.storeName }}</h2>
              <div class="qb-table-wrap">
                <table class="qb-table">
                  <thead>
                    <tr>
                      <th>{{ labels.columnItem }}</th>
                      <th>{{ labels.columnQuantity }}</th>
                      <th>{{ labels.columnUnitPrice }}</th>
                      <th>{{ labels.columnTotal }}</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr
                      v-for="(line, index) in order.items"
                      :key="`${line.itemId ?? 'line'}-${index}`"
                    >
                      <td>{{ line.itemName }}</td>
                      <td>{{ line.quantity }}</td>
                      <td>{{ formatMoney(line.unitPrice, locale) }}</td>
                      <td>{{ formatMoney(line.lineTotal, locale) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div
                class="flex items-center justify-between gap-3 border-t border-[var(--ui-border)] pt-3 font-semibold"
              >
                <span>{{ labels.cashierTotal }}</span>
                <span>{{ formatMoney(order.totalAmount, locale) }}</span>
              </div>
            </section>

            <section class="qb-card flex flex-col gap-2 text-sm">
              <div class="flex flex-wrap gap-2">
                <span class="font-medium">{{ labels.cashierContact }}:</span>
                <span>{{ order.contactName }} · {{ order.contactPhone }}</span>
              </div>
              <div class="flex flex-wrap gap-2">
                <span class="font-medium">{{ labels.cashierDeliverTo }}:</span>
                <span>{{ order.deliveryAddress }}</span>
              </div>
              <div v-if="order.remark" class="flex flex-wrap gap-2">
                <span class="font-medium">{{ labels.cashierRemark }}:</span>
                <span>{{ order.remark }}</span>
              </div>
              <div v-if="order.paidAt" class="flex flex-wrap gap-2">
                <span class="font-medium">{{ labels.cashierPaidAt }}:</span>
                <span>{{ formatDateTime(order.paidAt, locale) }}</span>
              </div>
              <div v-if="order.paymentMethod" class="flex flex-wrap gap-2">
                <span class="font-medium">{{ labels.cashierPaidWith }}:</span>
                <span>{{ paymentMethodText(order.paymentMethod, labels) }}</span>
              </div>
            </section>
          </div>

          <aside class="qb-card flex flex-col gap-4 lg:sticky lg:top-4">
            <template v-if="isPendingPayment">
              <h2 class="text-lg font-semibold">{{ labels.cashierPaymentMethod }}</h2>

              <div class="flex flex-col gap-2">
                <label
                  v-for="method in paymentMethods"
                  :key="method.value"
                  class="flex cursor-pointer items-start gap-3 rounded-[var(--ui-radius)] border p-3 text-sm"
                  :class="
                    paymentMethod === method.value
                      ? 'border-[var(--ui-primary)] bg-[#eef6f2]'
                      : 'border-[var(--ui-border)]'
                  "
                >
                  <input
                    v-model="paymentMethod"
                    class="mt-1"
                    type="radio"
                    name="payment-method"
                    :value="method.value"
                  />
                  <span class="flex flex-col gap-0.5">
                    <span class="font-medium">{{ method.title }}</span>
                    <span class="text-xs text-[#52675c]">{{ method.hint }}</span>
                  </span>
                </label>
              </div>

              <p v-if="errorMessage" class="text-sm text-[#8a3025]" role="alert">
                {{ errorMessage }}
              </p>

              <Button type="button" data-variant="solid" :disabled="payPending" @click="handlePay">
                {{
                  payPending
                    ? labels.cashierPayPending
                    : interpolate(labels.cashierPay, {
                        amount: formatMoney(order.totalAmount, locale),
                      })
                }}
              </Button>

              <div class="flex flex-col gap-2 border-t border-[var(--ui-border)] pt-4">
                <p class="text-xs leading-relaxed text-[#52675c]">{{ labels.cashierCancelHint }}</p>
                <Button
                  type="button"
                  data-variant="destructive"
                  :disabled="cancelPending"
                  @click="handleCancel"
                >
                  {{
                    cancelPending
                      ? labels.cashierCancelPending
                      : cancelArmed
                        ? labels.cashierCancelConfirm
                        : labels.cashierCancel
                  }}
                </Button>
              </div>
            </template>

            <template v-else-if="isPaid">
              <div
                class="rounded-[var(--ui-radius)] border border-[#b9dcc8] bg-[#dff0e7] p-4"
                role="status"
              >
                <h2 class="text-lg font-semibold text-[#17563f]">
                  {{
                    order.status === 'PAID'
                      ? labels.cashierPaidTitle
                      : labels.cashierInProgressTitle
                  }}
                </h2>
                <p class="mt-1 text-sm text-[#17563f]">
                  {{
                    order.status === 'PAID'
                      ? interpolate(labels.cashierPaidDescription, { id: order.orderId })
                      : interpolate(labels.cashierInProgressDescription, {
                          status: orderStatusText(order.status, labels),
                        })
                  }}
                </p>
              </div>
              <Button
                type="button"
                data-variant="solid"
                @click="emit('navigate', { name: 'orders' })"
              >
                {{ labels.viewOrders }}
              </Button>
              <Button
                type="button"
                data-variant="outline"
                @click="emit('navigate', { name: 'home' })"
              >
                {{ labels.backToHome }}
              </Button>
            </template>

            <template v-else-if="isCancelled">
              <div class="flex flex-col gap-2" role="status">
                <h2 class="text-lg font-semibold">{{ labels.cashierCancelledTitle }}</h2>
                <p class="text-sm text-[#52675c]">{{ labels.cashierCancelledDescription }}</p>
              </div>
              <Button
                type="button"
                data-variant="solid"
                @click="emit('navigate', { name: 'home' })"
              >
                {{ labels.backToHome }}
              </Button>
              <Button
                type="button"
                data-variant="outline"
                @click="emit('navigate', { name: 'orders' })"
              >
                {{ labels.viewOrders }}
              </Button>
            </template>
          </aside>
        </div>
      </template>
    </CustomerOnlyGate>
  </section>
</template>

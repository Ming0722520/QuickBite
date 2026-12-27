<script setup lang="ts">
import type { OrderStatus } from '@/shared/api/generated/models'
import { locale } from '@/shared/i18n'
import { QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed, ref, watch } from 'vue'
import { useCancelOrderMutation } from './commands'
import CustomerOnlyGate from './CustomerOnlyGate.vue'
import { errorText } from './errors'
import { formatDateTime, formatMoney } from './format'
import { useOrderingLabels } from './labels'
import type { OrderingRoute } from './navigation'
import OrderStatusBadge from './OrderStatusBadge.vue'
import { useOrdersQuery, useSessionQuery } from './queries'
import { ORDER_STATUS_VALUES, orderStatusText, paymentMethodText } from './status'

const props = defineProps<{ status?: OrderStatus }>()
const emit = defineEmits<{
  navigate: [route: OrderingRoute]
  'update:status': [status: OrderStatus | undefined]
}>()
const labels = useOrderingLabels()

const session = useSessionQuery()
const isCustomer = computed(() => session.data.value?.role === 'CUSTOMER')

const ordersQuery = useOrdersQuery(
  () => props.status,
  () => isCustomer.value,
)
const orders = computed(() => ordersQuery.data.value ?? [])
const isPending = computed(() => ordersQuery.isPending.value)
const isError = computed(() => ordersQuery.isError.value)
const error = computed(() => ordersQuery.error.value)
function retry(): void {
  void ordersQuery.refetch()
}

const filters = computed<{ value: OrderStatus | undefined; label: string }[]>(() => [
  { value: undefined, label: labels.value.ordersFilterAll },
  ...ORDER_STATUS_VALUES.map((status) => ({
    value: status as OrderStatus | undefined,
    label: orderStatusText(status, labels.value),
  })),
])

function selectStatus(status: OrderStatus | undefined): void {
  emit('update:status', status)
}

const cancelArmedId = ref<number | null>(null)
const cancellingId = ref<number | null>(null)
const actionError = ref('')
const { mutateAsync: cancelOrder, isPending: cancelPending } = useCancelOrderMutation()

async function handleCancel(orderId: number): Promise<void> {
  if (cancelPending.value) return
  actionError.value = ''
  if (cancelArmedId.value !== orderId) {
    cancelArmedId.value = orderId
    return
  }
  cancellingId.value = orderId
  try {
    await cancelOrder(orderId)
    cancelArmedId.value = null
  } catch (caught) {
    cancelArmedId.value = null
    actionError.value = errorText(caught, labels.value)
  } finally {
    cancellingId.value = null
  }
}

function cancelButtonText(orderId: number): string {
  if (cancelPending.value && cancellingId.value === orderId) return labels.value.ordersCancelPending
  return cancelArmedId.value === orderId
    ? labels.value.ordersCancelConfirm
    : labels.value.ordersCancel
}

watch(
  () => props.status,
  () => {
    cancelArmedId.value = null
    actionError.value = ''
  },
)
</script>

<template>
  <section class="flex flex-col gap-5">
    <header>
      <h1 class="text-2xl font-semibold">{{ labels.ordersTitle }}</h1>
      <p class="mt-1 text-sm text-[#52675c]">{{ labels.ordersSubtitle }}</p>
    </header>

    <CustomerOnlyGate>
      <div class="flex flex-col gap-2" role="group" :aria-label="labels.ordersFilterLabel">
        <span class="text-sm font-medium">{{ labels.ordersFilterLabel }}</span>
        <div class="flex flex-wrap gap-2">
          <button
            v-for="filter in filters"
            :key="filter.value ?? 'ALL'"
            type="button"
            class="rounded-full border px-3 py-1 text-sm font-medium"
            :class="
              status === filter.value
                ? 'border-[var(--ui-primary)] bg-[var(--ui-primary)] text-white'
                : 'border-[var(--ui-border)] bg-[var(--ui-background)] text-[var(--ui-foreground)]'
            "
            :aria-pressed="status === filter.value"
            @click="selectStatus(filter.value)"
          >
            {{ filter.label }}
          </button>
        </div>
      </div>

      <p v-if="isPending" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

      <QbState
        v-else-if="isError"
        kind="error"
        :title="labels.errorTitle"
        :description="errorText(error, labels)"
        :action-label="labels.retry"
        @action="retry"
      />

      <QbState
        v-else-if="orders.length === 0"
        kind="empty"
        :title="status ? labels.ordersEmptyFilteredTitle : labels.ordersEmptyTitle"
        :description="
          status ? labels.ordersEmptyFilteredDescription : labels.ordersEmptyDescription
        "
        :action-label="status ? labels.ordersFilterAll : labels.backToHome"
        @action="status ? selectStatus(undefined) : emit('navigate', { name: 'home' })"
      />

      <template v-else>
        <p
          v-if="actionError"
          class="rounded border border-[#e3b7ae] bg-[#f7e3df] px-3 py-2 text-sm text-[#8a3025]"
          role="alert"
        >
          {{ actionError }}
        </p>

        <div class="flex flex-col gap-4">
          <article v-for="order in orders" :key="order.orderId" class="qb-card flex flex-col gap-3">
            <div class="flex flex-wrap items-start justify-between gap-2">
              <div class="flex flex-col gap-1">
                <div class="flex flex-wrap items-center gap-2">
                  <h2 class="text-lg font-semibold">{{ order.storeName }}</h2>
                  <span class="text-sm text-[#52675c]">#{{ order.orderId }}</span>
                </div>
                <p class="text-xs text-[#52675c]">
                  {{ labels.ordersOrderedAt }}: {{ formatDateTime(order.createdAt, locale) }}
                  <template v-if="order.paidAt">
                    · {{ labels.cashierPaidAt }}: {{ formatDateTime(order.paidAt, locale) }}
                  </template>
                </p>
              </div>
              <OrderStatusBadge :status="order.status" />
            </div>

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
                    :key="`${order.orderId}-${line.itemId ?? 'line'}-${index}`"
                  >
                    <td>{{ line.itemName }}</td>
                    <td>{{ line.quantity }}</td>
                    <td>{{ formatMoney(line.unitPrice, locale) }}</td>
                    <td>{{ formatMoney(line.lineTotal, locale) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div class="flex flex-wrap items-start justify-between gap-3 text-sm">
              <div class="flex flex-col gap-1 text-[#52675c]">
                <span
                  >{{ labels.ordersContact }}: {{ order.contactName }} ·
                  {{ order.contactPhone }}</span
                >
                <span>{{ labels.ordersAddress }}: {{ order.deliveryAddress }}</span>
                <span v-if="order.remark">{{ labels.ordersRemark }}: {{ order.remark }}</span>
                <span v-if="order.paymentMethod">
                  {{ labels.cashierPaidWith }}: {{ paymentMethodText(order.paymentMethod, labels) }}
                </span>
              </div>
              <div class="text-base font-semibold">
                {{ labels.ordersTotal }}: {{ formatMoney(order.totalAmount, locale) }}
              </div>
            </div>

            <div v-if="order.status === 'PENDING_PAYMENT'" class="flex flex-wrap gap-2">
              <Button
                type="button"
                data-variant="solid"
                @click="emit('navigate', { name: 'pay', orderId: order.orderId })"
              >
                {{ labels.ordersPay }}
              </Button>
              <Button
                type="button"
                data-variant="destructive"
                :disabled="cancelPending"
                @click="handleCancel(order.orderId)"
              >
                {{ cancelButtonText(order.orderId) }}
              </Button>
            </div>
          </article>
        </div>
      </template>
    </CustomerOnlyGate>
  </section>
</template>

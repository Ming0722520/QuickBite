<script setup lang="ts">
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Textarea } from '@ui-sdk/vue/textarea'
import { computed, ref, useId, watch } from 'vue'
import { useCreateOrderMutation } from './commands'
import CustomerOnlyGate from './CustomerOnlyGate.vue'
import { errorText } from './errors'
import { formatMoney, interpolate } from './format'
import { useOrderingLabels } from './labels'
import type { OrderingRoute } from './navigation'
import { useCheckoutPreviewQuery, useSessionQuery } from './queries'

const props = defineProps<{ storeId: number }>()
const emit = defineEmits<{ navigate: [route: OrderingRoute] }>()
const labels = useOrderingLabels()
const id = useId()

const session = useSessionQuery()
const isCustomer = computed(() => session.data.value?.role === 'CUSTOMER')

const previewQuery = useCheckoutPreviewQuery(
  () => props.storeId,
  () => isCustomer.value,
)
const preview = computed(() => previewQuery.data.value ?? null)
const isPending = computed(() => previewQuery.isPending.value)
const isError = computed(() => previewQuery.isError.value)
const error = computed(() => previewQuery.error.value)
function retry(): void {
  void previewQuery.refetch()
}

const selectedAddressId = ref<number | null>(null)
const remark = ref('')
const errorMessage = ref('')

watch(
  preview,
  (current) => {
    if (!current) return
    const exists = current.addresses.some(
      (address) => address.addressId === selectedAddressId.value,
    )
    if (!exists) {
      selectedAddressId.value = current.defaultAddressId ?? current.addresses[0]?.addressId ?? null
    }
  },
  { immediate: true },
)

const { mutateAsync: createOrder, isPending: createPending } = useCreateOrderMutation(
  () => props.storeId,
)

async function submit(): Promise<void> {
  if (createPending.value) return
  errorMessage.value = ''
  if (selectedAddressId.value == null) {
    errorMessage.value = labels.value.checkoutAddressRequired
    return
  }
  const trimmedRemark = remark.value.trim()
  try {
    const order = await createOrder({
      storeId: props.storeId,
      addressId: selectedAddressId.value,
      remark: trimmedRemark ? trimmedRemark : null,
    })
    emit('navigate', { name: 'pay', orderId: order.orderId })
  } catch (caught) {
    errorMessage.value = errorText(caught, labels.value)
  }
}

watch(
  () => props.storeId,
  () => {
    selectedAddressId.value = null
    remark.value = ''
    errorMessage.value = ''
  },
)
</script>

<template>
  <section class="flex flex-col gap-5">
    <header class="flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 class="text-2xl font-semibold">{{ labels.checkoutTitle }}</h1>
        <p class="mt-1 max-w-2xl text-sm text-[#52675c]">{{ labels.checkoutSubtitle }}</p>
      </div>
      <Button
        type="button"
        data-variant="outline"
        @click="emit('navigate', { name: 'store', storeId })"
      >
        {{ labels.backToMenu }}
      </Button>
    </header>

    <CustomerOnlyGate>
      <p v-if="isPending" class="text-sm text-[#52675c]" role="status">
        {{ labels.loading }}
      </p>

      <QbState
        v-else-if="isError"
        kind="error"
        :title="labels.errorTitle"
        :description="errorText(error, labels)"
        :action-label="labels.retry"
        @action="retry"
      />

      <template v-else-if="preview">
        <QbState
          v-if="preview.totalQuantity === 0 || preview.items.length === 0"
          kind="empty"
          :title="labels.checkoutEmptyTitle"
          :description="labels.checkoutEmptyDescription"
          :action-label="labels.backToMenu"
          @action="emit('navigate', { name: 'store', storeId })"
        />

        <QbState
          v-else-if="!preview.storeOpen"
          kind="empty"
          :title="labels.checkoutClosedTitle"
          :description="labels.checkoutClosedDescription"
          :action-label="labels.backToMenu"
          @action="emit('navigate', { name: 'store', storeId })"
        />

        <QbState
          v-else-if="preview.hasUnavailableItems"
          kind="empty"
          :title="labels.checkoutUnavailableTitle"
          :description="labels.checkoutUnavailableDescription"
          :action-label="labels.backToMenu"
          @action="emit('navigate', { name: 'store', storeId })"
        />

        <QbState
          v-else-if="preview.addresses.length === 0"
          kind="empty"
          :title="labels.checkoutAddressEmptyTitle"
          :description="labels.checkoutAddressEmptyDescription"
          :action-label="labels.backToHome"
          @action="emit('navigate', { name: 'home' })"
        />

        <form
          v-else
          class="grid gap-5 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start"
          @submit.prevent="submit"
        >
          <div class="flex flex-col gap-5">
            <section class="qb-card flex flex-col gap-1">
              <h2 class="text-lg font-semibold">{{ preview.storeName }}</h2>
              <p class="text-sm text-[#52675c]">
                {{ preview.storeAddress }}, {{ preview.storeCity }} · {{ preview.openingHours }}
              </p>
            </section>

            <section class="qb-card flex flex-col gap-3">
              <h2 class="text-lg font-semibold">{{ labels.checkoutItems }}</h2>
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
                    <tr v-for="item in preview.items" :key="item.cartItemId">
                      <td>{{ item.itemName }}</td>
                      <td>{{ item.quantity }}</td>
                      <td>{{ formatMoney(item.unitPrice, locale) }}</td>
                      <td>{{ formatMoney(item.lineTotal, locale) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </section>

            <section class="qb-card flex flex-col gap-3">
              <h2 class="text-lg font-semibold">{{ labels.checkoutAddressTitle }}</h2>
              <div class="flex flex-col gap-2">
                <label
                  v-for="address in preview.addresses"
                  :key="address.addressId"
                  class="flex cursor-pointer items-start gap-3 rounded-[var(--ui-radius)] border p-3 text-sm"
                  :class="
                    selectedAddressId === address.addressId
                      ? 'border-[var(--ui-primary)] bg-[#eef6f2]'
                      : 'border-[var(--ui-border)]'
                  "
                >
                  <input
                    v-model="selectedAddressId"
                    class="mt-1"
                    type="radio"
                    name="delivery-address"
                    :value="address.addressId"
                  />
                  <span class="flex min-w-0 flex-col gap-0.5">
                    <span class="flex flex-wrap items-center gap-2 font-medium">
                      <span>{{ address.recipientName }} · {{ address.recipientPhone }}</span>
                      <QbBadge v-if="address.isDefault" tone="info">
                        {{ labels.checkoutDefaultTag }}
                      </QbBadge>
                    </span>
                    <span>{{ address.addressLine }}, {{ address.city }}</span>
                    <span v-if="address.label" class="text-xs text-[#52675c]">
                      {{ address.label }}
                    </span>
                  </span>
                </label>
              </div>
            </section>

            <section class="qb-card flex flex-col gap-2">
              <label :for="`${id}-remark`" class="text-sm font-medium">
                {{ labels.checkoutRemarkLabel }}
              </label>
              <Textarea
                :id="`${id}-remark`"
                v-model:value="remark"
                :rows="3"
                :maxlength="255"
                :placeholder="labels.checkoutRemarkPlaceholder"
              />
              <p class="text-right text-xs text-[#52675c]">{{ remark.length }}/255</p>
            </section>
          </div>

          <aside class="qb-card flex flex-col gap-3 lg:sticky lg:top-4">
            <h2 class="text-lg font-semibold">{{ labels.checkoutSummary }}</h2>
            <div class="flex items-center justify-between gap-3 text-sm">
              <span>
                {{ labels.checkoutItems }} ·
                {{ interpolate(labels.cartTotalItems, { count: preview.totalQuantity }) }}
              </span>
              <span>{{ formatMoney(preview.totalAmount, locale) }}</span>
            </div>
            <div
              class="flex items-center justify-between gap-3 border-t border-[var(--ui-border)] pt-3 text-base font-semibold"
            >
              <span>{{ labels.checkoutTotal }}</span>
              <span>{{ formatMoney(preview.totalAmount, locale) }}</span>
            </div>

            <p v-if="errorMessage" class="text-sm text-[#8a3025]" role="alert">
              {{ errorMessage }}
            </p>

            <Button type="submit" data-variant="solid" :disabled="createPending">
              {{ createPending ? labels.checkoutSubmitPending : labels.checkoutSubmit }}
            </Button>
            <p class="text-xs leading-relaxed text-[#52675c]">{{ labels.checkoutSubmitHint }}</p>
          </aside>
        </form>
      </template>
    </CustomerOnlyGate>
  </section>
</template>

<script setup lang="ts">
import type { Cart } from '@/shared/api/generated/models'
import { formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { useOrderingLabels } from './labels'
import { interpolate } from './text'

const props = withDefaults(
  defineProps<{
    open: boolean
    cart?: Cart | null
    storeName?: string
    pending?: boolean
    busyLineId?: number | null
    errorMessage?: string
  }>(),
  { cart: null, storeName: '', pending: false, busyLineId: null, errorMessage: '' },
)

const emit = defineEmits<{
  close: []
  updateQuantity: [payload: { cartItemId: number; quantity: number }]
  remove: [cartItemId: number]
  clear: []
  checkout: []
}>()

const labels = useOrderingLabels()
const lines = computed(() => props.cart?.items ?? [])
const isEmpty = computed(() => lines.value.length === 0)
const checkoutDisabled = computed(
  () =>
    props.pending ||
    !props.cart ||
    !props.cart.storeOpen ||
    props.cart.hasUnavailableItems ||
    lines.value.length === 0,
)
const storeLabel = computed(() => props.storeName || props.cart?.storeName || '')

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && props.open) emit('close')
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="fixed inset-0 z-40 flex justify-end">
      <button
        type="button"
        class="absolute inset-0 cursor-default bg-black/35"
        :aria-label="labels.cartClose"
        @click="emit('close')"
      ></button>

      <aside
        class="relative z-10 flex h-full w-full max-w-md flex-col border-l border-[var(--ui-border)] bg-[var(--ui-background)] shadow-2xl"
        role="dialog"
        aria-modal="true"
        :aria-label="labels.cartTitle"
      >
        <header
          class="flex items-center justify-between gap-3 border-b border-[var(--ui-border)] px-5 py-4"
        >
          <div>
            <h2 class="text-lg font-semibold">{{ labels.cartTitle }}</h2>
            <p v-if="storeLabel" class="mt-0.5 text-xs text-[#52675c]">
              {{ interpolate(labels.cartStoreScopedHint, { store: storeLabel }) }}
            </p>
          </div>
          <Button type="button" data-variant="outline" @click="emit('close')">
            {{ labels.cartClose }}
          </Button>
        </header>

        <div v-if="isEmpty" class="flex-1 overflow-y-auto p-5">
          <QbState
            kind="empty"
            :title="labels.cartEmptyTitle"
            :description="labels.cartEmptyDescription"
          />
        </div>

        <template v-else>
          <div class="flex-1 overflow-y-auto">
            <ul class="divide-y divide-[var(--ui-border)]">
              <li
                v-for="line in lines"
                :key="line.cartItemId"
                class="flex items-start gap-3 px-5 py-4"
              >
                <img
                  v-if="line.imageUrl"
                  :src="line.imageUrl"
                  alt=""
                  class="h-16 w-16 shrink-0 rounded object-cover"
                />
                <div class="min-w-0 flex-1">
                  <div class="flex flex-wrap items-center gap-2">
                    <span class="font-medium">{{ line.itemName }}</span>
                    <QbBadge v-if="!line.available" tone="danger">
                      {{ labels.dishUnavailable }}
                    </QbBadge>
                  </div>
                  <p class="mt-1 text-sm text-[#52675c]">
                    {{ formatMoney(line.unitPrice, locale) }}
                  </p>

                  <div class="mt-2 flex flex-wrap items-center gap-3">
                    <div v-if="line.available" class="flex items-center gap-2">
                      <button
                        type="button"
                        class="h-8 w-8 rounded border border-[var(--ui-border)] text-base leading-none disabled:opacity-40"
                        :aria-label="interpolate(labels.dishDecrease, { name: line.itemName })"
                        :disabled="pending || busyLineId === line.cartItemId || line.quantity <= 1"
                        @click="
                          emit('updateQuantity', {
                            cartItemId: line.cartItemId,
                            quantity: line.quantity - 1,
                          })
                        "
                      >
                        −
                      </button>
                      <span class="min-w-6 text-center text-sm font-semibold">
                        {{ line.quantity }}
                      </span>
                      <button
                        type="button"
                        class="h-8 w-8 rounded border border-[var(--ui-border)] text-base leading-none disabled:opacity-40"
                        :aria-label="interpolate(labels.dishIncrease, { name: line.itemName })"
                        :disabled="pending || busyLineId === line.cartItemId || line.quantity >= 99"
                        @click="
                          emit('updateQuantity', {
                            cartItemId: line.cartItemId,
                            quantity: line.quantity + 1,
                          })
                        "
                      >
                        +
                      </button>
                    </div>
                    <Button
                      type="button"
                      data-variant="outline"
                      :disabled="pending || busyLineId === line.cartItemId"
                      @click="emit('remove', line.cartItemId)"
                    >
                      {{ interpolate(labels.cartRemoveItem, { name: line.itemName }) }}
                    </Button>
                  </div>
                </div>
                <div class="shrink-0 text-right font-semibold">
                  {{ formatMoney(line.lineTotal, locale) }}
                </div>
              </li>
            </ul>
          </div>

          <footer class="border-t border-[var(--ui-border)] px-5 py-4">
            <p
              v-if="cart && cart.hasUnavailableItems"
              class="mb-3 rounded border border-[#f1d58b] bg-[#f8edcf] px-3 py-2 text-sm text-[#6b4700]"
              role="alert"
            >
              {{ labels.cartUnavailableNotice }}
            </p>
            <p
              v-if="cart && !cart.storeOpen"
              class="mb-3 rounded border border-[#f1d58b] bg-[#f8edcf] px-3 py-2 text-sm text-[#6b4700]"
            >
              {{ labels.cartStoreClosedNotice }}
            </p>
            <p v-if="errorMessage" class="mb-3 text-sm text-[#8a3025]" role="alert">
              {{ errorMessage }}
            </p>

            <div class="flex items-center justify-between gap-3">
              <span class="text-sm text-[#52675c]">
                {{ labels.cartSubtotal }} ·
                {{ interpolate(labels.cartTotalItems, { count: cart?.totalQuantity ?? 0 }) }}
              </span>
              <span class="text-lg font-semibold">
                {{ formatMoney(cart?.subtotal ?? 0, locale) }}
              </span>
            </div>

            <div class="mt-3 flex flex-col gap-2">
              <Button
                type="button"
                data-variant="solid"
                :disabled="checkoutDisabled"
                @click="emit('checkout')"
              >
                {{ labels.cartCheckout }}
              </Button>
              <Button
                type="button"
                data-variant="outline"
                :disabled="pending"
                @click="emit('clear')"
              >
                {{ labels.cartClear }}
              </Button>
            </div>
          </footer>
        </template>
      </aside>
    </div>
  </Teleport>
</template>

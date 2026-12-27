<script setup lang="ts">
import type { CartItem, MenuItem } from '@/shared/api/generated/models'
import { formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed } from 'vue'
import { useOrderingLabels } from './labels'
import { interpolate } from './text'

const props = withDefaults(
  defineProps<{
    item: MenuItem
    cartItem?: CartItem
    signedIn: boolean
    busy?: boolean
  }>(),
  { cartItem: undefined, busy: false },
)

const emit = defineEmits<{
  add: [itemId: number]
  setQuantity: [payload: { cartItemId: number; quantity: number }]
  remove: [cartItemId: number]
}>()

const labels = useOrderingLabels()
const priceText = computed(() => formatMoney(props.item.price, locale.value))
const unavailable = computed(() => !props.item.isAvailable || props.cartItem?.available === false)
const canIncrement = computed(() => (props.cartItem?.quantity ?? 0) < 99)
</script>

<template>
  <article class="qb-card flex flex-col gap-2">
    <div class="flex items-start justify-between gap-3">
      <div class="min-w-0">
        <h4 class="font-semibold">{{ item.name }}</h4>
        <p v-if="item.description" class="mt-1 text-sm text-[#52675c]">{{ item.description }}</p>
      </div>
      <span class="shrink-0 font-semibold">{{ priceText }}</span>
    </div>

    <div class="mt-1 flex flex-wrap items-center justify-between gap-2">
      <QbBadge v-if="unavailable" tone="danger">{{ labels.dishUnavailable }}</QbBadge>
      <span v-else></span>

      <template v-if="unavailable">
        <Button
          v-if="cartItem"
          type="button"
          data-variant="outline"
          :disabled="busy"
          @click="emit('remove', cartItem.cartItemId)"
        >
          {{ interpolate(labels.cartRemoveItem, { name: item.name }) }}
        </Button>
        <span v-else></span>
      </template>

      <div v-else-if="cartItem" class="flex items-center gap-2">
        <button
          type="button"
          class="h-8 w-8 rounded border border-[var(--ui-border)] text-base leading-none disabled:opacity-40"
          :aria-label="interpolate(labels.dishDecrease, { name: item.name })"
          :disabled="busy || cartItem.quantity <= 1"
          @click="
            emit('setQuantity', {
              cartItemId: cartItem.cartItemId,
              quantity: cartItem.quantity - 1,
            })
          "
        >
          −
        </button>
        <span class="min-w-6 text-center text-sm font-semibold">{{ cartItem.quantity }}</span>
        <button
          type="button"
          class="h-8 w-8 rounded border border-[var(--ui-border)] text-base leading-none disabled:opacity-40"
          :aria-label="interpolate(labels.dishIncrease, { name: item.name })"
          :disabled="busy || !canIncrement"
          @click="
            emit('setQuantity', {
              cartItemId: cartItem.cartItemId,
              quantity: cartItem.quantity + 1,
            })
          "
        >
          +
        </button>
      </div>

      <Button
        v-else
        type="button"
        data-variant="solid"
        :disabled="busy"
        @click="emit('add', item.itemId)"
      >
        {{ signedIn ? labels.dishAdd : labels.dishSignInToAdd }}
      </Button>
    </div>
  </article>
</template>

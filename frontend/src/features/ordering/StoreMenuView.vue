<script setup lang="ts">
import type { CartItem, MenuCategory } from '@/shared/api/generated/models'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed, ref, watch } from 'vue'
import AccountBar from './AccountBar.vue'
import CartDrawer from './CartDrawer.vue'
import {
  useAddCartItemMutation,
  useClearCartMutation,
  useLogoutMutation,
  useRemoveCartItemMutation,
  useUpdateCartItemMutation,
} from './commands'
import { errorText } from './errors'
import { formatMoney, interpolate } from './format'
import { useOrderingLabels } from './labels'
import MenuItemCard from './MenuItemCard.vue'
import type { OrderingRoute } from './navigation'
import { useCartQuery, useSessionQuery, useStoreMenuQuery } from './queries'
import SignInCard from './SignInCard.vue'

interface MenuGroup {
  category: MenuCategory
  children: MenuCategory[]
}

const props = defineProps<{ storeId: number }>()
const emit = defineEmits<{ navigate: [route: OrderingRoute] }>()
const labels = useOrderingLabels()

const signInPanel = ref<HTMLElement | null>(null)

const session = useSessionQuery()
const sessionUser = computed(() => session.data.value ?? null)
const isCustomer = computed(() => sessionUser.value?.role === 'CUSTOMER')
const sessionPending = computed(() => session.isPending.value)
const sessionError = computed(() => session.isError.value)
const sessionErrorValue = computed(() => session.error.value)
function refetchSession(): void {
  void session.refetch()
}

const { mutateAsync: logout, isPending: loggingOut } = useLogoutMutation()
async function switchAccount(): Promise<void> {
  try {
    await logout()
  } catch {
    // Keep the current account when logout fails; the user can retry.
  }
}

const menuQuery = useStoreMenuQuery(() => props.storeId)
const menu = computed(() => menuQuery.data.value ?? null)
const menuPending = computed(() => menuQuery.isPending.value)
const menuError = computed(() => menuQuery.isError.value)
const menuErrorValue = computed(() => menuQuery.error.value)
function retryMenu(): void {
  void menuQuery.refetch()
}

const cartQuery = useCartQuery(
  () => props.storeId,
  () => isCustomer.value,
)
const cart = computed(() => cartQuery.data.value ?? null)
const cartLoading = computed(() => isCustomer.value && cartQuery.isPending.value)
const cartError = computed(() => isCustomer.value && cartQuery.isError.value)
const cartErrorValue = computed(() => cartQuery.error.value)
function retryCart(): void {
  void cartQuery.refetch()
}

const drawerOpen = ref(false)
const actionError = ref('')
const addingItemId = ref<number | null>(null)
const updatingLineId = ref<number | null>(null)
const removingLineId = ref<number | null>(null)

const { mutateAsync: addItem, isPending: addPending } = useAddCartItemMutation(() => props.storeId)
const { mutateAsync: updateLine, isPending: updatePending } = useUpdateCartItemMutation(
  () => props.storeId,
)
const { mutateAsync: removeLine, isPending: removePending } = useRemoveCartItemMutation(
  () => props.storeId,
)
const { mutateAsync: clearCart, isPending: clearPending } = useClearCartMutation(
  () => props.storeId,
)

const cartPending = computed(
  () => addPending.value || updatePending.value || removePending.value || clearPending.value,
)

const cartByItem = computed(() => {
  const map = new Map<number, CartItem>()
  for (const line of cart.value?.items ?? []) {
    map.set(line.itemId, line)
  }
  return map
})

const visibleGroups = computed<MenuGroup[]>(() => {
  const categories = menu.value?.categories ?? []
  if (categories.length === 0) return []
  const ids = new Set(categories.map((category) => category.categoryId))
  const childrenByParent = new Map<number, MenuCategory[]>()
  const roots: MenuCategory[] = []
  for (const category of categories) {
    if (category.parentId != null && ids.has(category.parentId)) {
      const list = childrenByParent.get(category.parentId) ?? []
      list.push(category)
      childrenByParent.set(category.parentId, list)
    } else {
      roots.push(category)
    }
  }
  return roots
    .map((category) => ({ category, children: childrenByParent.get(category.categoryId) ?? [] }))
    .filter(
      (group) =>
        group.category.items.length > 0 || group.children.some((child) => child.items.length > 0),
    )
})

function isItemBusy(itemId: number, cartItem: CartItem | undefined): boolean {
  if (addingItemId.value === itemId) return true
  if (!cartItem) return false
  return (
    updatingLineId.value === cartItem.cartItemId || removingLineId.value === cartItem.cartItemId
  )
}

async function handleAdd(itemId: number): Promise<void> {
  if (!isCustomer.value) {
    signInPanel.value?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
    return
  }
  if (addingItemId.value !== null) return
  actionError.value = ''
  addingItemId.value = itemId
  try {
    await addItem({ itemId, quantity: 1 })
  } catch (error) {
    actionError.value = errorText(error, labels.value)
  } finally {
    addingItemId.value = null
  }
}

async function handleSetQuantity(payload: { cartItemId: number; quantity: number }): Promise<void> {
  if (updatingLineId.value !== null) return
  if (payload.quantity < 1 || payload.quantity > 99) return
  actionError.value = ''
  updatingLineId.value = payload.cartItemId
  try {
    await updateLine(payload)
  } catch (error) {
    actionError.value = errorText(error, labels.value)
  } finally {
    updatingLineId.value = null
  }
}

async function handleRemove(cartItemId: number): Promise<void> {
  if (removingLineId.value !== null) return
  actionError.value = ''
  removingLineId.value = cartItemId
  try {
    await removeLine(cartItemId)
  } catch (error) {
    actionError.value = errorText(error, labels.value)
  } finally {
    removingLineId.value = null
  }
}

async function handleClear(): Promise<void> {
  if (clearPending.value) return
  actionError.value = ''
  try {
    await clearCart()
  } catch (error) {
    actionError.value = errorText(error, labels.value)
  }
}

function handleCloseDrawer(): void {
  drawerOpen.value = false
}

function handleCheckout(): void {
  drawerOpen.value = false
  emit('navigate', { name: 'checkout', storeId: props.storeId })
}

watch(
  () => props.storeId,
  () => {
    drawerOpen.value = false
    actionError.value = ''
    addingItemId.value = null
    updatingLineId.value = null
    removingLineId.value = null
  },
)
</script>

<template>
  <section class="flex flex-col gap-5">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <Button type="button" data-variant="outline" @click="emit('navigate', { name: 'home' })">
        {{ labels.menuBackStores }}
      </Button>
      <div class="flex flex-wrap items-center gap-2">
        <Button
          v-if="isCustomer && cart && cart.totalQuantity > 0"
          type="button"
          data-variant="solid"
          @click="drawerOpen = true"
        >
          {{ labels.cartOpen }} ·
          {{ interpolate(labels.cartTotalItems, { count: cart.totalQuantity }) }} ·
          {{ formatMoney(cart.subtotal, locale) }}
        </Button>
        <Button
          v-if="isCustomer"
          type="button"
          data-variant="outline"
          @click="emit('navigate', { name: 'orders' })"
        >
          {{ labels.viewOrders }}
        </Button>
      </div>
    </div>

    <AccountBar v-if="isCustomer" />

    <div v-if="!isCustomer" ref="signInPanel" class="flex flex-col gap-3">
      <p v-if="sessionPending" class="text-sm text-[#52675c]" role="status">
        {{ labels.loading }}
      </p>
      <QbState
        v-else-if="sessionError"
        kind="error"
        :title="labels.errorTitle"
        :description="errorText(sessionErrorValue, labels)"
        :action-label="labels.retry"
        @action="refetchSession"
      />
      <div v-else-if="sessionUser" class="qb-card mx-auto max-w-md text-center">
        <h2 class="text-lg font-semibold">{{ labels.customerOnlyTitle }}</h2>
        <p class="mt-1 text-sm text-[#52675c]">{{ labels.customerOnlyDescription }}</p>
        <Button
          class="mt-4"
          type="button"
          data-variant="outline"
          :disabled="loggingOut"
          @click="switchAccount"
        >
          {{ labels.switchAccount }}
        </Button>
      </div>
      <SignInCard v-else />
    </div>

    <p v-if="menuPending" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

    <QbState
      v-else-if="menuError"
      kind="error"
      :title="labels.errorTitle"
      :description="errorText(menuErrorValue, labels)"
      :action-label="labels.retry"
      @action="retryMenu"
    />

    <template v-else-if="menu">
      <header class="qb-card flex flex-col gap-2">
        <div class="flex flex-wrap items-center gap-2">
          <h1 class="text-2xl font-semibold">{{ menu.store.name }}</h1>
          <QbBadge v-if="menu.store.cuisineType" tone="neutral">
            {{ menu.store.cuisineType }}
          </QbBadge>
          <QbBadge :tone="menu.store.isOpen ? 'success' : 'neutral'">
            {{ menu.store.isOpen ? labels.storeOpen : labels.storeClosedNow }}
          </QbBadge>
        </div>
        <p v-if="menu.store.description" class="text-sm text-[#52675c]">
          {{ menu.store.description }}
        </p>
        <dl class="grid gap-2 text-sm text-[#52675c] sm:grid-cols-3">
          <div>
            <dt class="font-medium text-[var(--ui-foreground)]">{{ labels.menuAddress }}</dt>
            <dd>{{ menu.store.address }}, {{ menu.store.city }}</dd>
          </div>
          <div>
            <dt class="font-medium text-[var(--ui-foreground)]">{{ labels.menuHours }}</dt>
            <dd>{{ menu.store.openingHours }}</dd>
          </div>
          <div>
            <dt class="font-medium text-[var(--ui-foreground)]">{{ labels.menuPhone }}</dt>
            <dd>{{ menu.store.phone || '—' }}</dd>
          </div>
        </dl>
        <p
          v-if="!menu.store.isOpen"
          class="mt-1 rounded border border-[#f1d58b] bg-[#f8edcf] px-3 py-2 text-sm text-[#6b4700]"
          role="status"
        >
          {{ labels.menuClosedNotice }}
        </p>
      </header>

      <p
        v-if="actionError"
        class="rounded border border-[#e3b7ae] bg-[#f7e3df] px-3 py-2 text-sm text-[#8a3025]"
        role="alert"
      >
        {{ actionError }}
      </p>
      <p
        v-if="cartError"
        class="rounded border border-[#e3b7ae] bg-[#f7e3df] px-3 py-2 text-sm text-[#8a3025]"
        role="alert"
      >
        {{ errorText(cartErrorValue, labels) }}
        <button type="button" class="underline" @click="retryCart">{{ labels.retry }}</button>
      </p>
      <p v-if="cartLoading" class="text-sm text-[#52675c]" role="status">{{ labels.loading }}</p>

      <QbState
        v-if="visibleGroups.length === 0"
        kind="empty"
        :title="labels.menuEmptyTitle"
        :description="labels.menuEmptyDescription"
      />

      <div v-else class="flex flex-col gap-6">
        <section
          v-for="group in visibleGroups"
          :key="group.category.categoryId"
          class="flex flex-col gap-3"
        >
          <h2 class="text-xl font-semibold">{{ group.category.name }}</h2>

          <div v-if="group.category.items.length > 0" class="grid gap-3 sm:grid-cols-2">
            <MenuItemCard
              v-for="item in group.category.items"
              :key="item.itemId"
              :item="item"
              :cart-item="cartByItem.get(item.itemId)"
              :signed-in="isCustomer"
              :busy="isItemBusy(item.itemId, cartByItem.get(item.itemId))"
              @add="handleAdd"
              @set-quantity="handleSetQuantity"
              @remove="handleRemove"
            />
          </div>

          <div v-for="child in group.children" :key="child.categoryId" class="flex flex-col gap-3">
            <h3 class="text-lg font-semibold">{{ child.name }}</h3>
            <div class="grid gap-3 sm:grid-cols-2">
              <MenuItemCard
                v-for="item in child.items"
                :key="item.itemId"
                :item="item"
                :cart-item="cartByItem.get(item.itemId)"
                :signed-in="isCustomer"
                :busy="isItemBusy(item.itemId, cartByItem.get(item.itemId))"
                @add="handleAdd"
                @set-quantity="handleSetQuantity"
                @remove="handleRemove"
              />
            </div>
          </div>
        </section>
      </div>

      <div
        v-if="isCustomer && cart && cart.totalQuantity > 0 && !drawerOpen"
        class="sticky bottom-3 z-20"
      >
        <Button type="button" data-variant="solid" class="w-full" @click="drawerOpen = true">
          <span class="flex w-full items-center justify-between gap-4">
            <span>
              {{ labels.cartOpen }} ·
              {{ interpolate(labels.cartTotalItems, { count: cart.totalQuantity }) }}
            </span>
            <span>{{ formatMoney(cart.subtotal, locale) }}</span>
          </span>
        </Button>
      </div>
    </template>

    <CartDrawer
      :open="drawerOpen"
      :cart="cart"
      :store-name="menu?.store.name ?? ''"
      :pending="cartPending"
      :busy-line-id="updatingLineId ?? removingLineId"
      :error-message="actionError"
      @close="handleCloseDrawer"
      @update-quantity="handleSetQuantity"
      @remove="handleRemove"
      @clear="handleClear"
      @checkout="handleCheckout"
    />
  </section>
</template>

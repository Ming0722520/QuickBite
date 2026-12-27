import type {
  CartItemAddRequest,
  CreateOrderRequest,
  LoginRequest,
  PayOrderRequest,
} from '@/shared/api/generated/models'
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import * as api from './api'
import { isConflict } from './errors'
import { orderingKeys } from './queries'

/**
 * Write-side commands for the ordering feature. Each mutation applies the
 * server response to the cache on success, invalidates affected keys, and on a
 * `409` conflict refetches the authoritative state *before* the error surfaces
 * to the caller so the UI never shows stale quantities or order status.
 */

export function useLoginMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: LoginRequest) => api.signIn(body),
    onSuccess: (user) => {
      queryClient.setQueryData(orderingKeys.session, user)
    },
  })
}

export function useLogoutMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.signOut(),
    onSuccess: async () => {
      queryClient.setQueryData(orderingKeys.session, null)
      await Promise.all([
        queryClient.removeQueries({ queryKey: orderingKeys.cartRoot }),
        queryClient.removeQueries({ queryKey: orderingKeys.checkoutRoot }),
        queryClient.removeQueries({ queryKey: orderingKeys.ordersRoot }),
      ])
    },
  })
}

export function useAddCartItemMutation(storeId: () => number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CartItemAddRequest) => api.addItemToCart(body),
    onSuccess: (cart) => {
      queryClient.setQueryData(orderingKeys.cart(storeId()), cart)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) })
    },
    onError: async (error) => {
      if (isConflict(error)) {
        await queryClient.refetchQueries({ queryKey: orderingKeys.cart(storeId()) })
      }
    },
  })
}

export function useUpdateCartItemMutation(storeId: () => number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (variables: { cartItemId: number; quantity: number }) =>
      api.updateCartLine(variables.cartItemId, { quantity: variables.quantity }),
    onSuccess: (cart) => {
      queryClient.setQueryData(orderingKeys.cart(storeId()), cart)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) })
    },
    onError: async (error) => {
      if (isConflict(error)) {
        await queryClient.refetchQueries({ queryKey: orderingKeys.cart(storeId()) })
      }
    },
  })
}

export function useRemoveCartItemMutation(storeId: () => number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (cartItemId: number) => api.removeCartLine(cartItemId),
    onSuccess: (cart) => {
      queryClient.setQueryData(orderingKeys.cart(storeId()), cart)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) })
    },
    onError: async (error) => {
      if (isConflict(error)) {
        await queryClient.refetchQueries({ queryKey: orderingKeys.cart(storeId()) })
      }
    },
  })
}

export function useClearCartMutation(storeId: () => number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.clearStoreCart(storeId()),
    onSuccess: (cart) => {
      queryClient.setQueryData(orderingKeys.cart(storeId()), cart)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) })
    },
    onError: async (error) => {
      if (isConflict(error)) {
        await queryClient.refetchQueries({ queryKey: orderingKeys.cart(storeId()) })
      }
    },
  })
}

export function useCreateOrderMutation(storeId: () => number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateOrderRequest) => api.placeOrder(body),
    onSuccess: (order) => {
      queryClient.setQueryData(orderingKeys.orderDetail(order.orderId), order)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.cart(storeId()) })
      void queryClient.invalidateQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) })
      void queryClient.invalidateQueries({ queryKey: orderingKeys.orderListsRoot })
    },
    onError: async (error) => {
      if (isConflict(error)) {
        await Promise.all([
          queryClient.refetchQueries({ queryKey: orderingKeys.checkoutPreview(storeId()) }),
          queryClient.refetchQueries({ queryKey: orderingKeys.cart(storeId()) }),
        ])
      }
    },
  })
}

export function usePayOrderMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (variables: { orderId: number; paymentMethod: PayOrderRequest['paymentMethod'] }) =>
      api.submitPayment(variables.orderId, { paymentMethod: variables.paymentMethod }),
    onSuccess: (order) => {
      queryClient.setQueryData(orderingKeys.orderDetail(order.orderId), order)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.orderListsRoot })
    },
    onError: async (error, variables) => {
      if (isConflict(error)) {
        await Promise.all([
          queryClient.refetchQueries({ queryKey: orderingKeys.orderDetail(variables.orderId) }),
          queryClient.refetchQueries({ queryKey: orderingKeys.orderListsRoot }),
        ])
      }
    },
  })
}

export function useCancelOrderMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (orderId: number) => api.cancelPendingOrder(orderId),
    onSuccess: (order) => {
      queryClient.setQueryData(orderingKeys.orderDetail(order.orderId), order)
      void queryClient.invalidateQueries({ queryKey: orderingKeys.orderListsRoot })
    },
    onError: async (error, orderId) => {
      if (isConflict(error)) {
        await Promise.all([
          queryClient.refetchQueries({ queryKey: orderingKeys.orderDetail(orderId) }),
          queryClient.refetchQueries({ queryKey: orderingKeys.orderListsRoot }),
        ])
      }
    },
  })
}

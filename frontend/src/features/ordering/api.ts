import {
  addCartItem,
  cancelOrder as cancelOrderRequest,
  clearCart as clearCartRequest,
  createOrder as createOrderRequest,
  getCart,
  getCheckoutPreview,
  getCurrentUser,
  getOrder,
  getStoreMenu,
  listOrders,
  login as loginRequest,
  logout as logoutRequest,
  payOrder,
  removeCartItem,
  searchStores,
  updateCartItem,
} from '@/shared/api/generated/endpoints'
import type {
  AuthUser,
  Cart,
  CartItemAddRequest,
  CartItemUpdateRequest,
  CheckoutPreview,
  CreateOrderRequest,
  LoginRequest,
  OrderDetail,
  OrderStatus,
  PayOrderRequest,
  SearchStoresParams,
  StoreMenu,
  StoreSearchResult,
} from '@/shared/api/generated/models'
import { isUnauthorized } from './errors'

/**
 * Transport layer for the ordering feature. Every generated endpoint keeps the
 * full `{ code, message, data }` envelope; this module unwraps `res.data` so
 * queries, commands and components work with plain domain models.
 */

export async function fetchSession(signal?: AbortSignal): Promise<AuthUser | null> {
  try {
    const response = await getCurrentUser(signal ? { signal } : undefined)
    return response.data
  } catch (error) {
    if (isUnauthorized(error)) return null
    throw error
  }
}

export async function signIn(body: LoginRequest): Promise<AuthUser> {
  const response = await loginRequest(body)
  return response.data
}

export async function signOut(): Promise<void> {
  await logoutRequest()
}

export async function fetchStores(
  city: string,
  keyword: string,
  signal?: AbortSignal,
): Promise<StoreSearchResult> {
  const params: SearchStoresParams = {}
  if (city) params.city = city
  if (keyword) params.keyword = keyword
  const response = await searchStores(params, signal ? { signal } : undefined)
  return response.data
}

export async function fetchStoreMenu(storeId: number, signal?: AbortSignal): Promise<StoreMenu> {
  const response = await getStoreMenu(storeId, signal ? { signal } : undefined)
  return response.data
}

export async function fetchCart(storeId: number, signal?: AbortSignal): Promise<Cart> {
  const response = await getCart({ storeId }, signal ? { signal } : undefined)
  return response.data
}

export async function addItemToCart(body: CartItemAddRequest): Promise<Cart> {
  const response = await addCartItem(body)
  return response.data
}

export async function updateCartLine(
  cartItemId: number,
  body: CartItemUpdateRequest,
): Promise<Cart> {
  const response = await updateCartItem(cartItemId, body)
  return response.data
}

export async function removeCartLine(cartItemId: number): Promise<Cart> {
  const response = await removeCartItem(cartItemId)
  return response.data
}

export async function clearStoreCart(storeId: number): Promise<Cart> {
  const response = await clearCartRequest({ storeId })
  return response.data
}

export async function fetchCheckoutPreview(
  storeId: number,
  signal?: AbortSignal,
): Promise<CheckoutPreview> {
  const response = await getCheckoutPreview({ storeId }, signal ? { signal } : undefined)
  return response.data
}

export async function placeOrder(body: CreateOrderRequest): Promise<OrderDetail> {
  const response = await createOrderRequest(body)
  return response.data
}

export async function fetchOrders(
  status: OrderStatus | undefined,
  signal?: AbortSignal,
): Promise<OrderDetail[]> {
  const response = await listOrders(
    status ? { status } : undefined,
    signal ? { signal } : undefined,
  )
  return response.data
}

export async function fetchOrder(orderId: number, signal?: AbortSignal): Promise<OrderDetail> {
  const response = await getOrder(orderId, signal ? { signal } : undefined)
  return response.data
}

export async function submitPayment(orderId: number, body: PayOrderRequest): Promise<OrderDetail> {
  const response = await payOrder(orderId, body)
  return response.data
}

export async function cancelPendingOrder(orderId: number): Promise<OrderDetail> {
  const response = await cancelOrderRequest(orderId)
  return response.data
}

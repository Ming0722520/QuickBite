import type { MerchantOrder, MerchantOrderFilterStatus } from '@/shared/api/generated/models'
import {
  acceptMerchantOrder,
  listMerchantOrders,
  readyMerchantOrder,
} from '@/shared/api/generated/endpoints/merchant-orders/merchant-orders'

export async function fetchMerchantOrders(
  storeId: number,
  status: MerchantOrderFilterStatus | null,
  signal?: AbortSignal,
): Promise<MerchantOrder[]> {
  const response = await listMerchantOrders(storeId, status ? { status } : undefined, { signal })
  return response.data
}

export async function acceptOrder(storeId: number, orderId: number): Promise<MerchantOrder> {
  const response = await acceptMerchantOrder(storeId, orderId)
  return response.data
}

export async function markOrderReady(storeId: number, orderId: number): Promise<MerchantOrder> {
  const response = await readyMerchantOrder(storeId, orderId)
  return response.data
}

export function merchantOrdersEventUrl(storeId: number): string {
  return `/api/merchant/stores/${storeId}/orders/event`
}

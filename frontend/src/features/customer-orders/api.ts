import { listOrders } from '@/shared/api/generated/endpoints'
import type { CustomerOrderSummary } from '@/shared/api/generated/models'

interface OrderSummarySource {
  orderId: number
  storeId: number
  storeName: string
  status: CustomerOrderSummary['status']
  totalAmount: number
  deliveryAddress: string
  paidAt?: string | null
  createdAt: string
  updatedAt: string
  itemCount?: number
  items?: { quantity: number }[]
}

/**
 * Adapts the shared `GET /api/orders` list into the summary shape consumed by
 * this feature while preserving compatibility with summary-only payloads.
 */
export async function fetchCustomerOrders(signal?: AbortSignal): Promise<CustomerOrderSummary[]> {
  const response = await listOrders(undefined, signal ? { signal } : undefined)
  return (response.data as unknown as OrderSummarySource[]).map((order) => ({
    orderId: order.orderId,
    storeId: order.storeId,
    storeName: order.storeName,
    status: order.status,
    totalAmount: order.totalAmount,
    itemCount:
      typeof order.itemCount === 'number'
        ? order.itemCount
        : (order.items ?? []).reduce((total, item) => total + item.quantity, 0),
    deliveryAddress: order.deliveryAddress,
    paidAt: order.paidAt ?? null,
    createdAt: order.createdAt,
    updatedAt: order.updatedAt,
  }))
}

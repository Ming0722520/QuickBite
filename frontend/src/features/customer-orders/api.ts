import type { CustomerOrderSummary } from '@/shared/api/generated/models'
import { listCustomerOrders } from '@/shared/api/generated/endpoints/customer-orders/customer-orders'

export async function fetchCustomerOrders(signal?: AbortSignal): Promise<CustomerOrderSummary[]> {
  const response = await listCustomerOrders({ signal })
  return response.data
}

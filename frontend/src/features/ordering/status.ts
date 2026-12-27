import type { OrderStatus } from '@/shared/api/generated/models'
import type { BadgeTone } from '@/shared/ui'
import type { OrderingLabels } from './labels'

export const ORDER_STATUS_VALUES = [
  'PENDING_PAYMENT',
  'PAID',
  'PREPARING',
  'READY',
  'DELIVERING',
  'DELIVERED',
  'CANCELLED',
] as const satisfies readonly OrderStatus[]

const STATUS_TONES: Record<OrderStatus, BadgeTone> = {
  PENDING_PAYMENT: 'warning',
  PAID: 'info',
  PREPARING: 'info',
  READY: 'info',
  DELIVERING: 'info',
  DELIVERED: 'success',
  CANCELLED: 'neutral',
}

export function orderStatusTone(status: OrderStatus): BadgeTone {
  return STATUS_TONES[status]
}

export function orderStatusText(status: OrderStatus, labels: OrderingLabels): string {
  switch (status) {
    case 'PENDING_PAYMENT':
      return labels.statusPendingPayment
    case 'PAID':
      return labels.statusPaid
    case 'PREPARING':
      return labels.statusPreparing
    case 'READY':
      return labels.statusReady
    case 'DELIVERING':
      return labels.statusDelivering
    case 'DELIVERED':
      return labels.statusDelivered
    case 'CANCELLED':
      return labels.statusCancelled
  }
}

export function paymentMethodText(
  method: string | null | undefined,
  labels: OrderingLabels,
): string {
  switch (method?.toUpperCase()) {
    case 'CARD':
      return labels.methodCard
    case 'WALLET':
      return labels.methodWallet
    case 'CASH':
      return labels.methodCash
    case undefined:
    case '':
      return '—'
    default:
      return method ?? '—'
  }
}

import type { OrderStatus } from '@/shared/api/generated/models/orderStatus'
import { OrderStatus as ORDER_STATUS } from '@/shared/api/generated/models/orderStatus'
import type { Locale } from '@/shared/i18n'
import type { BadgeTone } from '@/shared/ui'

export const ORDER_STATUS_LABELS: Record<Locale, Record<OrderStatus, string>> = {
  en: {
    PENDING_PAYMENT: 'Pending payment',
    PAID: 'Paid',
    PREPARING: 'Preparing',
    READY: 'Ready for pickup',
    DELIVERING: 'Delivering',
    DELIVERED: 'Delivered',
    CANCELLED: 'Cancelled',
  },
  zh: {
    PENDING_PAYMENT: '待付款',
    PAID: '已付款',
    PREPARING: '备餐中',
    READY: '待取餐',
    DELIVERING: '配送中',
    DELIVERED: '已送达',
    CANCELLED: '已取消',
  },
}

export const ORDER_STATUS_TONES: Record<OrderStatus, BadgeTone> = {
  PENDING_PAYMENT: 'warning',
  PAID: 'info',
  PREPARING: 'warning',
  READY: 'info',
  DELIVERING: 'info',
  DELIVERED: 'success',
  CANCELLED: 'danger',
}

export const FULFILLMENT_STATUS_SEQUENCE: readonly OrderStatus[] = [
  ORDER_STATUS.PAID,
  ORDER_STATUS.PREPARING,
  ORDER_STATUS.READY,
  ORDER_STATUS.DELIVERING,
  ORDER_STATUS.DELIVERED,
]

export function orderStatusLabel(status: OrderStatus, locale: Locale): string {
  return ORDER_STATUS_LABELS[locale][status]
}

export function orderStatusTone(status: OrderStatus): BadgeTone {
  return ORDER_STATUS_TONES[status]
}

export function fulfillmentProgress(status: OrderStatus): number {
  const index = FULFILLMENT_STATUS_SEQUENCE.indexOf(status)
  return index < 0 ? 0 : index + 1
}

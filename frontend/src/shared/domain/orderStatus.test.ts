import { OrderStatus } from '@/shared/api/generated/models/orderStatus'
import { describe, expect, it } from 'vitest'
import {
  FULFILLMENT_STATUS_SEQUENCE,
  fulfillmentProgress,
  orderStatusLabel,
  orderStatusTone,
} from './orderStatus'

describe('order status presentation', () => {
  it('maps statuses to localized labels and semantic tones', () => {
    expect(orderStatusLabel(OrderStatus.PREPARING, 'en')).toBe('Preparing')
    expect(orderStatusLabel(OrderStatus.PREPARING, 'zh')).toBe('备餐中')
    expect(orderStatusTone(OrderStatus.DELIVERED)).toBe('success')
    expect(orderStatusTone(OrderStatus.CANCELLED)).toBe('danger')
  })

  it('maps the fulfillment sequence to a one-based progress count', () => {
    expect(FULFILLMENT_STATUS_SEQUENCE).toHaveLength(5)
    expect(fulfillmentProgress(OrderStatus.PAID)).toBe(1)
    expect(fulfillmentProgress(OrderStatus.DELIVERED)).toBe(5)
    expect(fulfillmentProgress(OrderStatus.CANCELLED)).toBe(0)
  })
})

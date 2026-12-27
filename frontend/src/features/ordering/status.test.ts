import { describe, expect, it } from 'vitest'
import { formatDateTime, formatMoney, interpolate } from './format'
import { orderingLabels } from './labels'
import { orderStatusText, ORDER_STATUS_VALUES, paymentMethodText } from './status'

describe('ordering presentation helpers', () => {
  it('interpolates named placeholders and keeps unknown ones intact', () => {
    expect(interpolate('{count} items', { count: 3 })).toBe('3 items')
    expect(interpolate('Hello {name}', {})).toBe('Hello {name}')
  })

  it('formats CNY amounts and timestamps for both locales', () => {
    expect(formatMoney(64.5, 'en')).toContain('64.50')
    expect(formatMoney(64.5, 'zh')).toContain('64.50')
    expect(formatDateTime('2026-12-27T10:30:00Z', 'en')).not.toBe('—')
    expect(formatDateTime(null, 'en')).toBe('—')
    expect(formatDateTime('not-a-date', 'en')).toBe('not-a-date')
  })

  it('covers all seven order statuses with localized labels and tones', () => {
    expect(ORDER_STATUS_VALUES).toHaveLength(7)
    for (const status of ORDER_STATUS_VALUES) {
      expect(orderStatusText(status, orderingLabels.en).length).toBeGreaterThan(0)
      expect(orderStatusText(status, orderingLabels.zh).length).toBeGreaterThan(0)
      expect(orderStatusText(status, orderingLabels.en)).not.toBe(
        orderStatusText(status, orderingLabels.zh),
      )
    }
    expect(orderStatusText('DELIVERED', orderingLabels.en)).toBe('Delivered')
    expect(orderStatusText('CANCELLED', orderingLabels.zh)).toBe('已取消')
  })

  it('maps payment methods regardless of case', () => {
    expect(paymentMethodText('CARD', orderingLabels.en)).toBe('Card')
    expect(paymentMethodText('wallet', orderingLabels.zh)).toBe('钱包余额')
    expect(paymentMethodText('CASH', orderingLabels.en)).toBe('Cash')
    expect(paymentMethodText(null, orderingLabels.en)).toBe('—')
  })
})

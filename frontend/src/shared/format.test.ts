import { describe, expect, it } from 'vitest'
import { formatDateTime, formatMoney } from './format'

describe('format helpers', () => {
  it('formats prices and invalid or missing timestamps safely', () => {
    expect(formatMoney(18.5, 'en')).toContain('18.50')
    expect(formatMoney(18.5, 'zh')).toContain('18.50')
    expect(formatDateTime(null, 'en')).toBe('-')
    expect(formatDateTime('not-a-date', 'zh')).toBe('not-a-date')
  })
})

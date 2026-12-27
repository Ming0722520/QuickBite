import type { OrderingLabels } from './labels'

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

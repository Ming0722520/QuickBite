/**
 * Member 2 ordering flow navigation targets. Feature components never import
 * `vue-router`; they emit these route intents and pages translate them into
 * concrete router pushes.
 */
export type OrderingRoute =
  | { name: 'stores' }
  | { name: 'store'; storeId: number }
  | { name: 'checkout'; storeId: number }
  | { name: 'pay'; orderId: number }
  | { name: 'orders' }

/** Shareable URL query state for the store/dish search page. */
export interface StoreFilters {
  city: string
  keyword: string
}

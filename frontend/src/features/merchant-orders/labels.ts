import type { Locale } from '@/shared/i18n'

export interface MerchantOrderLabels {
  title: string
  subtitle: string
  storeId: string
  storeIdPlaceholder: string
  applyStore: string
  storeInvalid: string
  storeRequiredTitle: string
  storeRequiredDescription: string
  statusFilter: string
  allStatuses: string
  refresh: string
  live: string
  connecting: string
  reconnecting: string
  closed: string
  loading: string
  loadFailedTitle: string
  loadFailedDescription: string
  forbiddenTitle: string
  forbiddenDescription: string
  signIn: string
  retry: string
  emptyTitle: string
  emptyDescription: string
  orderNumber: string
  items: string
  customer: string
  deliveryAddress: string
  remark: string
  noRemark: string
  payment: string
  paidAt: string
  updatedAt: string
  total: string
  accept: string
  accepting: string
  markReady: string
  markingReady: string
  conflict: string
  actionFailed: string
  quantity: string
}

export const merchantOrderLabels: Record<Locale, MerchantOrderLabels> = {
  en: {
    title: 'Merchant order workbench',
    subtitle: 'Track paid orders and move each order through preparation to pickup.',
    storeId: 'Store ID',
    storeIdPlaceholder: 'Enter an authorised store ID',
    applyStore: 'Open store',
    storeInvalid: 'Enter a positive numeric store ID.',
    storeRequiredTitle: 'Choose a store',
    storeRequiredDescription: 'Enter the store ID you manage to load its live orders.',
    statusFilter: 'Filter by order status',
    allStatuses: 'All',
    refresh: 'Refresh',
    live: 'Live updates connected',
    connecting: 'Connecting live updates',
    reconnecting: 'Reconnecting live updates',
    closed: 'Live updates disconnected',
    loading: 'Waiting for the current store snapshot...',
    loadFailedTitle: 'Orders could not be loaded',
    loadFailedDescription: 'Check the store ID and service connection, then try again.',
    forbiddenTitle: 'This store is not available',
    forbiddenDescription: 'The signed-in merchant account is not authorised for this store.',
    signIn: 'Sign in',
    retry: 'Try again',
    emptyTitle: 'No orders in this view',
    emptyDescription: 'Paid orders will appear here automatically.',
    orderNumber: 'Order',
    items: 'Items',
    customer: 'Customer',
    deliveryAddress: 'Delivery address',
    remark: 'Order note',
    noRemark: 'No note',
    payment: 'Payment',
    paidAt: 'Paid',
    updatedAt: 'Updated',
    total: 'Total',
    accept: 'Accept order',
    accepting: 'Accepting...',
    markReady: 'Mark ready',
    markingReady: 'Marking ready...',
    conflict: 'The order changed elsewhere. The latest snapshot has been loaded.',
    actionFailed: 'The order could not be updated. Try again.',
    quantity: 'Qty',
  },
  zh: {
    title: '商家订单工作台',
    subtitle: '跟踪已付款订单，并将订单从备餐推进到待取餐。',
    storeId: '门店 ID',
    storeIdPlaceholder: '输入已授权的门店 ID',
    applyStore: '打开门店',
    storeInvalid: '请输入大于 0 的门店 ID。',
    storeRequiredTitle: '选择门店',
    storeRequiredDescription: '输入你负责的门店 ID，以加载该门店的实时订单。',
    statusFilter: '按订单状态筛选',
    allStatuses: '全部',
    refresh: '刷新',
    live: '实时更新已连接',
    connecting: '正在连接实时更新',
    reconnecting: '实时更新重连中',
    closed: '实时更新已断开',
    loading: '正在等待当前门店快照...',
    loadFailedTitle: '订单加载失败',
    loadFailedDescription: '请检查门店 ID 与服务连接后重试。',
    forbiddenTitle: '无法访问该门店',
    forbiddenDescription: '当前商家账号没有该门店的管理授权。',
    signIn: '去登录',
    retry: '重试',
    emptyTitle: '当前视图没有订单',
    emptyDescription: '已付款订单会自动出现在这里。',
    orderNumber: '订单',
    items: '商品',
    customer: '顾客',
    deliveryAddress: '收货地址',
    remark: '订单备注',
    noRemark: '无备注',
    payment: '支付方式',
    paidAt: '付款时间',
    updatedAt: '更新时间',
    total: '合计',
    accept: '接单备餐',
    accepting: '正在接单...',
    markReady: '标记出餐',
    markingReady: '正在出餐...',
    conflict: '订单状态已在别处变化，已重新加载最新快照。',
    actionFailed: '订单更新失败，请重试。',
    quantity: '数量',
  },
}

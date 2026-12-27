import { locale } from '@/shared/i18n'
import { computed, type ComputedRef } from 'vue'

/** Bilingual dictionary owned by the ordering (store ordering & cashier) feature. */
export interface OrderingLabels {
  navHome: string
  navOrders: string
  loading: string
  retry: string
  errorTitle: string
  errorDescription: string
  conflictDescription: string
  sessionExpired: string
  notFoundDescription: string
  storeNotFoundTitle: string
  storeNotFoundDescription: string
  orderNotFoundTitle: string
  orderNotFoundDescription: string
  missingStoreTitle: string
  missingStoreDescription: string
  backToHome: string
  backToMenu: string
  viewOrders: string

  signInTitle: string
  signInDescription: string
  signInMissing: string
  emailLabel: string
  emailPlaceholder: string
  passwordLabel: string
  signInAction: string
  signInPending: string
  signInError: string
  signOut: string
  signedInAs: string
  customerOnlyTitle: string
  customerOnlyDescription: string
  switchAccount: string
  demoHint: string

  statusPendingPayment: string
  statusPaid: string
  statusPreparing: string
  statusReady: string
  statusDelivering: string
  statusDelivered: string
  statusCancelled: string

  methodCard: string
  methodWallet: string
  methodCash: string

  homeHeroTitle: string
  homeHeroSubtitle: string
  searchLabel: string
  searchPlaceholder: string
  cityLabel: string
  allCities: string
  searchAction: string
  clearFilters: string
  storesResultCount: string
  matchedDishes: string
  availableDishes: string
  storeOpen: string
  storeClosedNow: string
  viewMenu: string
  noStoresTitle: string
  noStoresDescription: string

  menuBackStores: string
  menuHours: string
  menuPhone: string
  menuAddress: string
  menuClosedNotice: string
  menuEmptyTitle: string
  menuEmptyDescription: string
  menuUncategorized: string
  dishAdd: string
  dishSignInToAdd: string
  dishUnavailable: string
  dishDecrease: string
  dishIncrease: string

  cartOpen: string
  cartTitle: string
  cartStoreScopedHint: string
  cartEmptyTitle: string
  cartEmptyDescription: string
  cartSubtotal: string
  cartTotalItems: string
  cartCheckout: string
  cartClear: string
  cartClose: string
  cartRemoveItem: string
  cartUnavailableNotice: string
  cartStoreClosedNotice: string

  checkoutTitle: string
  checkoutSubtitle: string
  checkoutStore: string
  checkoutItems: string
  checkoutAddressTitle: string
  checkoutAddressEmptyTitle: string
  checkoutAddressEmptyDescription: string
  checkoutDefaultTag: string
  checkoutRemarkLabel: string
  checkoutRemarkPlaceholder: string
  checkoutSummary: string
  checkoutTotal: string
  checkoutSubmit: string
  checkoutSubmitPending: string
  checkoutSubmitHint: string
  checkoutEmptyTitle: string
  checkoutEmptyDescription: string
  checkoutClosedTitle: string
  checkoutClosedDescription: string
  checkoutUnavailableTitle: string
  checkoutUnavailableDescription: string
  checkoutAddressRequired: string

  cashierTitle: string
  cashierSubtitle: string
  cashierOrderNumber: string
  cashierStatus: string
  cashierPaymentMethod: string
  payCard: string
  payCardHint: string
  payWallet: string
  payWalletHint: string
  payCash: string
  payCashHint: string
  cashierPay: string
  cashierPayPending: string
  cashierPaidTitle: string
  cashierPaidDescription: string
  cashierInProgressTitle: string
  cashierInProgressDescription: string
  cashierCancelledTitle: string
  cashierCancelledDescription: string
  cashierCancel: string
  cashierCancelConfirm: string
  cashierCancelPending: string
  cashierCancelHint: string
  cashierContact: string
  cashierDeliverTo: string
  cashierRemark: string
  cashierOrderTime: string
  cashierPaidAt: string
  cashierItems: string
  cashierTotal: string
  cashierPaidWith: string

  ordersTitle: string
  ordersSubtitle: string
  ordersFilterLabel: string
  ordersFilterAll: string
  ordersEmptyTitle: string
  ordersEmptyDescription: string
  ordersEmptyFilteredTitle: string
  ordersEmptyFilteredDescription: string
  ordersPay: string
  ordersCancel: string
  ordersCancelConfirm: string
  ordersCancelPending: string
  ordersOrderedAt: string
  ordersItems: string
  ordersTotal: string
  ordersAddress: string
  ordersContact: string
  ordersRemark: string

  columnItem: string
  columnQuantity: string
  columnUnitPrice: string
  columnTotal: string
}

export const orderingLabels: Record<'en' | 'zh', OrderingLabels> = {
  en: {
    navHome: 'Order food',
    navOrders: 'My orders',
    loading: 'Loading…',
    retry: 'Retry',
    errorTitle: 'Something went wrong',
    errorDescription: 'The request could not be completed. Please try again.',
    conflictDescription:
      'The information was out of date and has been refreshed. Please review it and try again.',
    sessionExpired: 'Your session has expired. Please sign in again.',
    notFoundDescription: 'The requested resource was not found or is no longer available.',
    storeNotFoundTitle: 'Store not found',
    storeNotFoundDescription: 'This store does not exist or has been removed.',
    orderNotFoundTitle: 'Order not found',
    orderNotFoundDescription: 'This order does not exist or you do not have access to it.',
    missingStoreTitle: 'Choose a store first',
    missingStoreDescription: 'Open a store menu and start an order from there.',
    backToHome: 'Browse stores',
    backToMenu: 'Back to menu',
    viewOrders: 'View my orders',

    signInTitle: 'Sign in to order',
    signInDescription: 'Use a customer account to keep a cart, check out and pay for your orders.',
    signInMissing: 'Enter your email and password to sign in.',
    emailLabel: 'Email',
    emailPlaceholder: 'you@example.com',
    passwordLabel: 'Password',
    signInAction: 'Sign in',
    signInPending: 'Signing in',
    signInError: 'Sign-in failed. Check your email and password.',
    signOut: 'Sign out',
    signedInAs: 'Signed in as {name}',
    customerOnlyTitle: 'Customer account required',
    customerOnlyDescription:
      'Ordering pages are available to customer accounts. Switch to a customer account to continue.',
    switchAccount: 'Switch account',
    demoHint: 'Demo customer: customer@quickbite.test / demo1234',

    statusPendingPayment: 'Pending payment',
    statusPaid: 'Paid',
    statusPreparing: 'Preparing',
    statusReady: 'Ready for pickup',
    statusDelivering: 'Delivering',
    statusDelivered: 'Delivered',
    statusCancelled: 'Cancelled',

    methodCard: 'Card',
    methodWallet: 'Wallet',
    methodCash: 'Cash',

    homeHeroTitle: 'Order fresh meals from nearby kitchens',
    homeHeroSubtitle: 'Search by store or dish, pick a kitchen, then check out and pay in seconds.',
    searchLabel: 'Search stores or dishes',
    searchPlaceholder: 'Try “chicken” or “QuickBite”',
    cityLabel: 'City',
    allCities: 'All cities',
    searchAction: 'Search',
    clearFilters: 'Clear filters',
    storesResultCount: '{count} stores',
    matchedDishes: 'Matching dishes: {dishes}',
    availableDishes: '{count} dishes available',
    storeOpen: 'Open',
    storeClosedNow: 'Closed now',
    viewMenu: 'View menu',
    noStoresTitle: 'No stores found',
    noStoresDescription: 'Try another keyword or clear the city filter.',
    menuBackStores: 'All stores',
    menuHours: 'Hours',
    menuPhone: 'Phone',
    menuAddress: 'Address',
    menuClosedNotice:
      'This store is closed right now. You can browse the menu, but orders cannot be placed.',
    menuEmptyTitle: 'No dishes yet',
    menuEmptyDescription: 'This store has not published any dishes.',
    menuUncategorized: 'More dishes',
    dishAdd: 'Add',
    dishSignInToAdd: 'Sign in to add',
    dishUnavailable: 'Unavailable',
    dishDecrease: 'Remove one {name}',
    dishIncrease: 'Add one {name}',

    cartOpen: 'Open cart',
    cartTitle: 'Your cart',
    cartStoreScopedHint: 'Your cart only holds items from {store}.',
    cartEmptyTitle: 'Your cart is empty',
    cartEmptyDescription: 'Add dishes from this store to get started.',
    cartSubtotal: 'Subtotal',
    cartTotalItems: '{count} items',
    cartCheckout: 'Go to checkout',
    cartClear: 'Clear cart',
    cartClose: 'Close cart',
    cartRemoveItem: 'Remove {name}',
    cartUnavailableNotice: 'Some items are unavailable now. Remove them before checkout.',
    cartStoreClosedNotice: 'The store is closed. Checkout is disabled for now.',

    checkoutTitle: 'Confirm your order',
    checkoutSubtitle:
      'Review your items and delivery address. Submitting locks prices and clears this store’s cart.',
    checkoutStore: 'Store',
    checkoutItems: 'Items',
    checkoutAddressTitle: 'Delivery address',
    checkoutAddressEmptyTitle: 'No delivery address',
    checkoutAddressEmptyDescription:
      'Add a delivery address in your profile before placing an order.',
    checkoutDefaultTag: 'Default',
    checkoutRemarkLabel: 'Note for the kitchen (optional)',
    checkoutRemarkPlaceholder: 'e.g. Less spicy, no cilantro',
    checkoutSummary: 'Payment summary',
    checkoutTotal: 'Total due',
    checkoutSubmit: 'Place order & lock',
    checkoutSubmitPending: 'Locking order',
    checkoutSubmitHint:
      'An unpaid order is created with your address, items and prices snapshotted. Pay on the next screen.',
    checkoutEmptyTitle: 'Nothing to check out',
    checkoutEmptyDescription: 'Add dishes from this store before checking out.',
    checkoutClosedTitle: 'Store is closed',
    checkoutClosedDescription:
      'Orders cannot be placed while the store is closed. Please come back during opening hours.',
    checkoutUnavailableTitle: 'Some items are unavailable',
    checkoutUnavailableDescription: 'Remove unavailable items in the cart before checking out.',
    checkoutAddressRequired: 'Choose a delivery address to continue.',

    cashierTitle: 'Cashier',
    cashierSubtitle: 'Complete payment to start fulfilment.',
    cashierOrderNumber: 'Order #{id}',
    cashierStatus: 'Status',
    cashierPaymentMethod: 'Payment method',
    payCard: 'Card',
    payCardHint: 'Pay with a bank card.',
    payWallet: 'Wallet',
    payWalletHint: 'Pay from your QuickBite wallet balance.',
    payCash: 'Cash on delivery',
    payCashHint: 'Pay cash when the order arrives.',
    cashierPay: 'Pay {amount}',
    cashierPayPending: 'Processing payment',
    cashierPaidTitle: 'Payment received',
    cashierPaidDescription:
      'Order #{id} is paid. The merchant has been notified and will start preparing it.',
    cashierInProgressTitle: 'Order already in progress',
    cashierInProgressDescription: 'This order is {status}. No further payment is needed.',
    cashierCancelledTitle: 'Order cancelled',
    cashierCancelledDescription:
      'This unpaid order was cancelled. You can place a new order from the menu.',
    cashierCancel: 'Cancel order',
    cashierCancelConfirm: 'Tap again to confirm cancel',
    cashierCancelPending: 'Cancelling',
    cashierCancelHint: 'Cancel this unpaid order. This action cannot be undone.',
    cashierContact: 'Contact',
    cashierDeliverTo: 'Deliver to',
    cashierRemark: 'Note',
    cashierOrderTime: 'Ordered at',
    cashierPaidAt: 'Paid at',
    cashierItems: 'Items',
    cashierTotal: 'Total',
    cashierPaidWith: 'Paid with',

    ordersTitle: 'My orders',
    ordersSubtitle: 'Track current orders, pay unpaid ones, or review your order history.',
    ordersFilterLabel: 'Filter by status',
    ordersFilterAll: 'All',
    ordersEmptyTitle: 'No orders yet',
    ordersEmptyDescription: 'When you place an order it will appear here.',
    ordersEmptyFilteredTitle: 'No orders in this status',
    ordersEmptyFilteredDescription: 'Try another status filter.',
    ordersPay: 'Pay now',
    ordersCancel: 'Cancel order',
    ordersCancelConfirm: 'Tap again to confirm cancel',
    ordersCancelPending: 'Cancelling',
    ordersOrderedAt: 'Ordered',
    ordersItems: 'Items',
    ordersTotal: 'Total',
    ordersAddress: 'Delivery address',
    ordersContact: 'Contact',
    ordersRemark: 'Note',

    columnItem: 'Item',
    columnQuantity: 'Qty',
    columnUnitPrice: 'Unit price',
    columnTotal: 'Subtotal',
  },
  zh: {
    navHome: '点餐',
    navOrders: '我的订单',
    loading: '加载中…',
    retry: '重试',
    errorTitle: '加载失败',
    errorDescription: '请求未能完成，请稍后重试。',
    conflictDescription: '数据已过期并已刷新，请核对后重试。',
    sessionExpired: '登录已过期，请重新登录。',
    notFoundDescription: '请求的内容不存在或已不可用。',
    storeNotFoundTitle: '未找到门店',
    storeNotFoundDescription: '该门店不存在或已下线。',
    orderNotFoundTitle: '未找到订单',
    orderNotFoundDescription: '该订单不存在或你无权查看。',
    missingStoreTitle: '请先选择门店',
    missingStoreDescription: '请从门店菜单页开始点餐。',
    backToHome: '浏览门店',
    backToMenu: '返回菜单',
    viewOrders: '查看我的订单',

    signInTitle: '登录后点餐',
    signInDescription: '请使用顾客账号保存购物车、结算并支付订单。',
    signInMissing: '请输入邮箱和密码后再登录。',
    emailLabel: '邮箱',
    emailPlaceholder: 'you@example.com',
    passwordLabel: '密码',
    signInAction: '登录',
    signInPending: '正在登录',
    signInError: '登录失败，请检查邮箱和密码。',
    signOut: '退出登录',
    signedInAs: '已登录：{name}',
    customerOnlyTitle: '需要顾客账号',
    customerOnlyDescription: '点餐页面仅限顾客账号使用，请切换为顾客账号后继续。',
    switchAccount: '切换账号',
    demoHint: '演示顾客：customer@quickbite.test / demo1234',

    statusPendingPayment: '待付款',
    statusPaid: '已付款',
    statusPreparing: '备餐中',
    statusReady: '待取餐',
    statusDelivering: '配送中',
    statusDelivered: '已送达',
    statusCancelled: '已取消',

    methodCard: '银行卡',
    methodWallet: '钱包余额',
    methodCash: '现金',

    homeHeroTitle: '附近好店，现点现做',
    homeHeroSubtitle: '按门店或菜品搜索，选好门店后即可结算付款。',
    searchLabel: '搜索门店或菜品',
    searchPlaceholder: '试试“鸡肉”或“QuickBite”',
    cityLabel: '城市',
    allCities: '全部城市',
    searchAction: '搜索',
    clearFilters: '清除筛选',
    storesResultCount: '{count} 家门店',
    matchedDishes: '匹配菜品：{dishes}',
    availableDishes: '{count} 道可售菜品',
    storeOpen: '营业中',
    storeClosedNow: '已打烊',
    viewMenu: '查看菜单',
    noStoresTitle: '没有找到门店',
    noStoresDescription: '请尝试其他关键词或清除城市筛选。',

    menuBackStores: '全部门店',
    menuHours: '营业时间',
    menuPhone: '联系电话',
    menuAddress: '门店地址',
    menuClosedNotice: '该门店当前已打烊，可浏览菜单但暂不可下单。',
    menuEmptyTitle: '暂无菜品',
    menuEmptyDescription: '该门店尚未上架菜品。',
    menuUncategorized: '更多菜品',
    dishAdd: '加入购物车',
    dishSignInToAdd: '登录后加购',
    dishUnavailable: '已下架',
    dishDecrease: '减少一份 {name}',
    dishIncrease: '增加一份 {name}',

    cartOpen: '打开购物车',
    cartTitle: '购物车',
    cartStoreScopedHint: '购物车仅包含 {store} 的商品。',
    cartEmptyTitle: '购物车是空的',
    cartEmptyDescription: '从本店添加菜品开始点餐吧。',
    cartSubtotal: '小计',
    cartTotalItems: '{count} 件商品',
    cartCheckout: '去结算',
    cartClear: '清空购物车',
    cartClose: '关闭购物车',
    cartRemoveItem: '移除 {name}',
    cartUnavailableNotice: '部分菜品已下架，请移除后再结算。',
    cartStoreClosedNotice: '门店已打烊，暂时无法结算。',

    checkoutTitle: '确认订单',
    checkoutSubtitle: '请核对商品与收货地址。提交后将锁定商品与价格，并清空本店购物车。',
    checkoutStore: '门店',
    checkoutItems: '商品',
    checkoutAddressTitle: '收货地址',
    checkoutAddressEmptyTitle: '暂无收货地址',
    checkoutAddressEmptyDescription: '请先在个人资料中新增收货地址，然后再下单。',
    checkoutDefaultTag: '默认',
    checkoutRemarkLabel: '给厨房的备注（选填）',
    checkoutRemarkPlaceholder: '例如：少辣、不要香菜',
    checkoutSummary: '金额明细',
    checkoutTotal: '应付合计',
    checkoutSubmit: '提交订单并锁单',
    checkoutSubmitPending: '正在锁单',
    checkoutSubmitHint:
      '提交后会生成待付款订单，并快照收货地址、菜品与价格；下一步进入收银台付款。',
    checkoutEmptyTitle: '购物车为空',
    checkoutEmptyDescription: '请先从本店添加菜品再结算。',
    checkoutClosedTitle: '门店已打烊',
    checkoutClosedDescription: '门店打烊期间无法下单，请在营业时间内再来。',
    checkoutUnavailableTitle: '部分菜品已下架',
    checkoutUnavailableDescription: '请先在购物车中移除已下架菜品再结算。',
    checkoutAddressRequired: '请选择收货地址后再提交。',

    cashierTitle: '收银台',
    cashierSubtitle: '完成付款后商家开始备餐。',
    cashierOrderNumber: '订单 #{id}',
    cashierStatus: '状态',
    cashierPaymentMethod: '付款方式',
    payCard: '银行卡',
    payCardHint: '使用银行卡付款。',
    payWallet: '钱包余额',
    payWalletHint: '使用 QuickBite 钱包余额付款。',
    payCash: '货到付款',
    payCashHint: '收货时以现金付款。',
    cashierPay: '支付 {amount}',
    cashierPayPending: '正在支付',
    cashierPaidTitle: '付款成功',
    cashierPaidDescription: '订单 #{id} 已付款，商家已收到通知并开始备餐。',
    cashierInProgressTitle: '订单已进入履约',
    cashierInProgressDescription: '订单当前状态：{status}，无需重复付款。',
    cashierCancelledTitle: '订单已取消',
    cashierCancelledDescription: '该未付款订单已取消，可在门店重新下单。',
    cashierCancel: '取消订单',
    cashierCancelConfirm: '再次点击确认取消',
    cashierCancelPending: '正在取消',
    cashierCancelHint: '取消后将无法恢复该未付款订单。',
    cashierContact: '联系人',
    cashierDeliverTo: '配送地址',
    cashierRemark: '备注',
    cashierOrderTime: '下单时间',
    cashierPaidAt: '付款时间',
    cashierItems: '商品',
    cashierTotal: '合计',
    cashierPaidWith: '付款方式',

    ordersTitle: '我的订单',
    ordersSubtitle: '跟进当前订单、继续支付未付订单或查看历史记录。',
    ordersFilterLabel: '按状态筛选',
    ordersFilterAll: '全部',
    ordersEmptyTitle: '暂无订单',
    ordersEmptyDescription: '下单后可在本页查看订单记录。',
    ordersEmptyFilteredTitle: '该状态下暂无订单',
    ordersEmptyFilteredDescription: '请选择其他状态筛选。',
    ordersPay: '去付款',
    ordersCancel: '取消订单',
    ordersCancelConfirm: '再次点击确认取消',
    ordersCancelPending: '正在取消',
    ordersOrderedAt: '下单时间',
    ordersItems: '商品',
    ordersTotal: '合计',
    ordersAddress: '收货地址',
    ordersContact: '联系人',
    ordersRemark: '备注',

    columnItem: '商品',
    columnQuantity: '数量',
    columnUnitPrice: '单价',
    columnTotal: '小计',
  },
}

export function useOrderingLabels(): ComputedRef<OrderingLabels> {
  return computed(() => orderingLabels[locale.value])
}

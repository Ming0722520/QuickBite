import type { Locale } from '@/shared/i18n'

export interface CourierLabels {
  title: string
  subtitle: string
  vehicle: string
  vehicleDescription: string
  vehicleBicycle: string
  vehicleEbike: string
  vehicleMotorcycle: string
  availability: string
  availabilityOn: string
  availabilityOff: string
  availabilityHint: string
  restBlocked: string
  live: string
  connecting: string
  reconnecting: string
  closed: string
  refresh: string
  loading: string
  loadFailedTitle: string
  loadFailedDescription: string
  forbiddenTitle: string
  forbiddenDescription: string
  signIn: string
  retry: string
  poolTab: string
  activeTab: string
  completedTab: string
  poolEmptyTitle: string
  poolEmptyDescription: string
  poolOfflineTitle: string
  poolOfflineDescription: string
  activeEmptyTitle: string
  activeEmptyDescription: string
  completedEmptyTitle: string
  completedEmptyDescription: string
  store: string
  pickupAddress: string
  deliveryAddress: string
  pickupAt: string
  deliverAt: string
  orderTotal: string
  remark: string
  noRemark: string
  claim: string
  claiming: string
  pickup: string
  pickingUp: string
  deliver: string
  delivering: string
  availableOnly: string
  claimConflict: string
  actionConflict: string
  actionFailed: string
  profileSaved: string
  profileConflict: string
  profileFailed: string
  activeCount: string
}

export const courierLabels: Record<Locale, CourierLabels> = {
  en: {
    title: 'Courier workspace',
    subtitle: 'Take available deliveries and move assigned orders to the customer door.',
    vehicle: 'Vehicle',
    vehicleDescription: 'Choose the vehicle used for current deliveries.',
    vehicleBicycle: 'Bicycle',
    vehicleEbike: 'E-bike',
    vehicleMotorcycle: 'Motorcycle',
    availability: 'Listening for deliveries',
    availabilityOn: 'Available',
    availabilityOff: 'Resting',
    availabilityHint: 'Resting couriers cannot claim new deliveries.',
    restBlocked: 'Finish active deliveries before switching to rest.',
    live: 'Delivery pool live',
    connecting: 'Connecting delivery pool',
    reconnecting: 'Reconnecting delivery pool',
    closed: 'Delivery pool disconnected',
    refresh: 'Refresh',
    loading: 'Preparing your delivery workspace...',
    loadFailedTitle: 'Courier workspace unavailable',
    loadFailedDescription: 'Check the connection and sign in again if needed.',
    forbiddenTitle: 'Courier access required',
    forbiddenDescription: 'Sign in with a courier account to open this workspace.',
    signIn: 'Sign in',
    retry: 'Try again',
    poolTab: 'Delivery pool',
    activeTab: 'My active deliveries',
    completedTab: 'Completed',
    poolEmptyTitle: 'No deliveries available',
    poolEmptyDescription: 'New ready orders will appear automatically.',
    poolOfflineTitle: 'You are resting',
    poolOfflineDescription: 'Switch to available when you are ready to accept deliveries.',
    activeEmptyTitle: 'No active deliveries',
    activeEmptyDescription: 'Claim a delivery from the pool to begin.',
    completedEmptyTitle: 'No completed deliveries yet',
    completedEmptyDescription: 'Delivered orders will remain here for reference.',
    store: 'Pickup store',
    pickupAddress: 'Pickup address',
    deliveryAddress: 'Delivery address',
    pickupAt: 'Picked up',
    deliverAt: 'Delivered',
    orderTotal: 'Order total',
    remark: 'Customer note',
    noRemark: 'No note',
    claim: 'Claim delivery',
    claiming: 'Claiming...',
    pickup: 'Confirm pickup',
    pickingUp: 'Confirming...',
    deliver: 'Confirm delivery',
    delivering: 'Confirming...',
    availableOnly: 'Switch to available before claiming.',
    claimConflict: 'Another courier claimed this delivery first. The pool was refreshed.',
    actionConflict: 'This delivery changed elsewhere. The latest snapshot was loaded.',
    actionFailed: 'The delivery could not be updated. Try again.',
    profileSaved: 'Courier settings saved.',
    profileConflict: 'Complete active deliveries before switching to rest.',
    profileFailed: 'Courier settings could not be saved.',
    activeCount: 'Active deliveries',
  },
  zh: {
    title: '骑手工作台',
    subtitle: '抢取待配送订单，并将已分配订单送到顾客门口。',
    vehicle: '配送车型',
    vehicleDescription: '选择当前配送使用的车型。',
    vehicleBicycle: '自行车',
    vehicleEbike: '电动车',
    vehicleMotorcycle: '摩托车',
    availability: '听单状态',
    availabilityOn: '听单中',
    availabilityOff: '休息中',
    availabilityHint: '休息中的骑手不能抢新配送单。',
    restBlocked: '完成在途单后才能切换为休息。',
    live: '配送池实时连接',
    connecting: '正在连接配送池',
    reconnecting: '配送池重连中',
    closed: '配送池已断开',
    refresh: '刷新',
    loading: '正在准备骑手工作台...',
    loadFailedTitle: '骑手工作台不可用',
    loadFailedDescription: '请检查网络，必要时重新登录。',
    forbiddenTitle: '需要骑手账号',
    forbiddenDescription: '请使用骑手账号登录后进入工作台。',
    signIn: '去登录',
    retry: '重试',
    poolTab: '待抢配送池',
    activeTab: '我的在途单',
    completedTab: '已完成',
    poolEmptyTitle: '当前没有可抢订单',
    poolEmptyDescription: '新的出餐订单会自动出现在这里。',
    poolOfflineTitle: '当前处于休息中',
    poolOfflineDescription: '准备接单后，将开关切换到听单中。',
    activeEmptyTitle: '当前没有在途单',
    activeEmptyDescription: '从配送池抢单后，订单会出现在这里。',
    completedEmptyTitle: '暂无已完成订单',
    completedEmptyDescription: '已送达订单会保留在这里供查看。',
    store: '取餐门店',
    pickupAddress: '取餐地址',
    deliveryAddress: '收货地址',
    pickupAt: '取餐时间',
    deliverAt: '送达时间',
    orderTotal: '订单金额',
    remark: '顾客备注',
    noRemark: '无备注',
    claim: '抢单',
    claiming: '正在抢单...',
    pickup: '确认取餐',
    pickingUp: '正在确认...',
    deliver: '确认送达',
    delivering: '正在确认...',
    availableOnly: '请先切换到听单中再抢单。',
    claimConflict: '该订单已被其他骑手抢走，配送池已刷新。',
    actionConflict: '配送状态已在别处变化，已重新加载最新快照。',
    actionFailed: '配送操作失败，请重试。',
    profileSaved: '骑手设置已保存。',
    profileConflict: '仍有在途单，暂时不能切换为休息。',
    profileFailed: '骑手设置保存失败。',
    activeCount: '在途单',
  },
}

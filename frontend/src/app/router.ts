import CashierPage from '@/pages/ordering/CashierPage.vue'
import CheckoutPage from '@/pages/ordering/CheckoutPage.vue'
import HomePage from '@/pages/ordering/HomePage.vue'
import OrdersPage from '@/pages/ordering/OrdersPage.vue'
import StoreMenuPage from '@/pages/ordering/StoreMenuPage.vue'
import AppShell from '@/shell/AppShell.vue'
import { createRouter, createWebHistory, type Router, type RouterHistory } from 'vue-router'

export function createAppRouter(history?: RouterHistory): Router {
  return createRouter({
    history: history ?? createWebHistory(),
    routes: [
      {
        path: '/',
        component: AppShell,
        children: [
          { path: '', name: 'home', component: HomePage },
          { path: 'stores/:id', name: 'store', component: StoreMenuPage },
          { path: 'checkout', name: 'checkout', component: CheckoutPage },
          { path: 'pay/:orderId', name: 'pay', component: CashierPage },
          { path: 'orders', name: 'orders', component: OrdersPage },
          {
            path: 'login',
            name: 'login',
            component: () => import('@/pages/auth/LoginPage.vue'),
          },
          {
            path: 'merchant/orders',
            name: 'merchant-orders',
            component: () => import('@/pages/merchant/MerchantOrdersPage.vue'),
          },
          {
            path: 'courier',
            name: 'courier',
            component: () => import('@/pages/courier/CourierPage.vue'),
          },
          {
            path: 'orders/:id',
            name: 'order-tracking',
            component: () => import('@/pages/tracking/OrderTrackingPage.vue'),
          },
          {
            path: 'health',
            name: 'health',
            component: () => import('@/pages/health/HealthCheckPage.vue'),
          },
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: '/' },
    ],
  })
}

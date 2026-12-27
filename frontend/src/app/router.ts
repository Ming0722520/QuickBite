import CustomerOrdersPage from '@/pages/orders/CustomerOrdersPage.vue'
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
          {
            path: '',
            name: 'home',
            component: () => import('@/pages/home/HomePage.vue'),
          },
          {
            path: 'stores',
            name: 'stores',
            component: () => import('@/pages/ordering/StoreSearchPage.vue'),
          },
          {
            path: 'stores/:id',
            name: 'store',
            component: () => import('@/pages/ordering/StoreMenuPage.vue'),
          },
          {
            path: 'checkout',
            name: 'checkout',
            component: () => import('@/pages/ordering/CheckoutPage.vue'),
          },
          {
            path: 'pay/:orderId',
            name: 'pay',
            component: () => import('@/pages/ordering/CashierPage.vue'),
          },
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
            path: 'orders',
            name: 'customer-orders',
            component: CustomerOrdersPage,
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

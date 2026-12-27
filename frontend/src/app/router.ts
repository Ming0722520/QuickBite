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
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: '/' },
    ],
  })
}

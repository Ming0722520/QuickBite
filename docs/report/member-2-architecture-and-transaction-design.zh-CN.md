# QuickBite 项目报告 —— 架构与事务设计

**成员二 · 门店点餐与收银（Store Ordering & Cashier）**  
中文对照版 · [English submission version](./member-2-architecture-and-transaction-design.md)

> 本文档对应成员二在 `awu123-create/QuickBite` 仓库（基线提交 `eb6b9d3`）中负责的纵向切片：
> **门店/菜品搜索 → 门店菜单与按店隔离购物车 → 结算确认与锁单（`PENDING_PAYMENT`）
> → 专属收银台付款（`PAID`）→ 从订单历史继续支付 / 取消未付订单（`CANCELLED`）**。
> 成员三已交付的工作区首页（`/`）、共享登录壳层（`/login`）与顾客订单历史（`/orders`）直接复用、不重复实现：
> 成员二只在现有页面上增加点餐入口卡片与待付款订单的继续支付/取消操作。本文档覆盖后端 `cart`、`order` 模块、
> 四个点餐流程自有前端路由、OpenAPI 契约与生成客户端，以及映射到成员四 LDM / PDM 的两步锁单与收银支付事务设计。
> 正式提交以英文版为准，本文为中文对照。

---

## 1. 职责范围与归属边界

### 1.1 成员二职责清单

| 维度 | 成员二职责 | 实现位置 |
|---|---|---|
| 前端路由（点餐流程） | `/stores`、`/stores/:id`、`/checkout`、`/pay/:orderId`；成员三 `/` 页面的点餐入口与 `/orders` 页面的付款/取消操作 | `frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage}.vue`；`pages/home/HomePage.vue`、`pages/orders/CustomerOrdersPage.vue` 集成扩展 |
| 后端模块 | `CartController`、`OrderController`、共享 `OrderStateService` | `modules.cart.internal.CartController`、`modules.order.internal.OrderController`、`modules.order.OrderStateService` |
| 主写数据表（3 张） | `cart_item`（cart 模块）；`orders`（创建、`PAID`、`CANCELLED`）与 `order_item`（order 模块） | `CartRepository` 只写 `cart_item`；`OrderRepository` 只写 `orders` / `order_item` |
| 两步锁单 | 单个本地 `@Transactional` 方法内原子写入地址/菜品/价格快照并清空本店购物车 | `OrderService.createOrder(...)` + `CartSettlementPort` |
| 收银支付事务 | 条件更新 `PENDING_PAYMENT → PAID` 并写入 `payment_method`、`paid_at`；条件取消 `PENDING_PAYMENT → CANCELLED`；事务提交后发布领域事件 | `OrderStateService.payOrder(...)`、`OrderStateService.cancelOrder(...)` |
| 契约与客户端 | OpenAPI 分片 `cart.yaml` / `order.yaml`、合并规范、Orval 类型化客户端 | `api/openapi/spec/{cart,order}.yaml`、`frontend/src/shared/api/generated/**` |

### 1.2 明确不属于成员二的内容

- **`PAID` 之后的履约状态流转**（`PAID → PREPARING → READY → DELIVERING → DELIVERED`）归成员三；成员二不写入这些状态，`payOrder` 止步于 `PAID`。
- **主数据写入**（`app_user`、`customer_address`、`store`、`merchant_store`、`menu_category`、`menu_item`）归成员一；成员二仅只读 `customer_address`、`store`、`menu_category`、`menu_item` 用于快照与点餐门面展示。
- **无 `payment` 表、无付款后取消、无退款**：`payment_method` 与 `paid_at` 内嵌在 `orders`；取消 SQL 的状态谓词只允许 `PENDING_PAYMENT`。
- **工作区首页、共享登录壳层与顾客订单历史**（`/`、`/login`、`/orders`、`features/auth`、`features/customer-orders`）归成员三；成员二保留这些文件不重复实现，仅在首页增加点餐入口、在历史页增加继续支付/取消操作。
- **不直接依赖 SSE**：订单模块通过 Spring 的 `ApplicationEventPublisher` 发布 `OrderStatusChangedEvent`；由成员三的 `SseNotificationListener` 在事务提交后调用 `SseHub` 推送。

---

## 2. 架构总览

### 2.1 后端模块结构与依赖规则

后端沿用全仓库约定：领域模块仅在根包公开最小跨模块契约，Controller、Service、Repository 与视图 record 全部留在 `modules.<module>.internal`。成员二对应：

| 包 | 公开（跨模块）契约 | 内部实现 | 只读关联表 | 写入表 |
|---|---|---|---|---|
| `com.quickbite.modules.cart` | `CartLine`、`CartSettlementPort` | `CartController`、`CartService`、`CartRepository`、`CartView`、`CartItemView`、`CartItemAddRequest`、`CartItemUpdateRequest`、`CartException` | `store`、`menu_item`、`menu_category` | **`cart_item`** |
| `com.quickbite.modules.order` | `OrderStatus`、`OrderDetail`、`OrderLine`、`OrderStateService`、`OrderStatusChangedEvent`、`OrderFulfillmentTransitions`、`OrderStatusSignal` | `OrderController`、`OrderService`、`OrderRepository`、`StorefrontController`、`StorefrontService`、`StorefrontRepository`、请求/响应 record、`OrderException`、`StorefrontException`；保留成员三的 `CustomerOrderRepository`、`CustomerOrderService`、`CustomerOrderSummaryView` | `store`、`menu_category`、`menu_item`、`customer_address` | **`orders`**、**`order_item`** |

两个关键边界决策：

1. **以购物车结算端口替代跨模块 SQL 写入。** 锁单事务必须在行锁保护下读取顾客本店购物车并删除对应行，但 `cart_item` 的写权限只属于 `modules.cart`。`cart` 根包的 `CartSettlementPort` 暴露 `loadStoreCart`、`loadStoreCartForUpdate`、`removeStoreCartItems` 三个方法，由 `CartRepository` 使用同一个 `JdbcClient` 连接实现，因此直接参与调用方已开启的事务，端口内部不会再开新事务。依赖方向严格保持 `order → cart`（无环），`cart` 对 `order` 零引用。
2. **点餐门面只读适配器位于 `order.internal`。** 基线仓库中成员一的 `store`、`menu`、`address` 模块尚未落地。为了让点餐流程页面与 `/stores` 入口可运行、同时不创建空占位模块、不越权写入他人归属表，`StorefrontController` / `StorefrontService` / `StorefrontRepository` 提供公开接口 `GET /api/stores` 与 `GET /api/stores/{storeId}/menu`，仅对 `store`、`menu_category`、`menu_item` 执行 `SELECT`。这是显式的只读适配层：不拥有任何写表 SQL，后续可原样迁移到成员一模块之后，HTTP 契约与数据库结构均无需变化。

```mermaid
flowchart LR
  subgraph WEB["Vue 3 SPA — frontend/src"]
    PAGES["pages/ordering/*.vue<br/>4 个点餐页面"]
    FEAT["features/ordering<br/>api · queries · commands · 视图 · 词典"]
    GEN["shared/api/generated<br/>Orval 生成客户端"]
    PAGES --> FEAT --> GEN
  end

  subgraph API["Spring Boot 3.5 — com.quickbite"]
    SF["order.internal<br/>StorefrontController / Service / Repository<br/>（只读）"]
    CC["cart.internal<br/>CartController → CartService → CartRepository"]
    OC["order.internal<br/>OrderController → OrderService"]
    OSS["order.OrderStateService"]
    PORT["cart.CartSettlementPort<br/>（公开契约）"]
    OR["order.internal.OrderRepository"]
    OC --> PORT
    OC --> OR
    OSS --> OR
    CC -. 实现 .-> PORT
  end

  GEN -->|"GET /api/stores, /api/stores/{id}/menu"| SF
  GEN -->|"/api/cart/**"| CC
  GEN -->|"/api/orders/**"| OC

  subgraph DB["MySQL 8.4"]
    CART[("cart_item")]
    ORD[("orders")]
    ITEM[("order_item")]
    READ[("store · menu_category · menu_item · customer_address<br/>仅 SELECT")]
  end

  CC -->|"写入"| CART
  OR -->|"写入"| ORD
  OR -->|"写入"| ITEM
  CC -->|"SELECT JOIN"| READ
  OR -->|"SELECT"| READ
  SF -->|"SELECT"| READ
```

上述规则由机制强制约束：ArchUnit 测试 `architecture.ModuleArchitectureTest` 校验 `internal` 封装、模块依赖无环以及 13 张表的独占写归属；`CartRepository` 不引用 `orders`/`order_item`，`OrderRepository` 不对 `cart_item` 发出任何 `INSERT`/`UPDATE`/`DELETE`。

### 2.2 REST 契约与统一响应信封

所有 JSON 接口统一返回 `{ "code": 0, "message": "ok", "data": ... }`；业务失败返回对应 HTTP 状态与非零业务码：`40000` 参数校验/格式错误、`40100` 未登录、`40300` 角色不符或非本人资源、`40400` 资源不存在、`40900` 状态/并发冲突。购物车、结算预览、订单、收银、取消接口均调用 `AuthService.requireCustomerId(session)`，同时校验会话已登录且角色为 `CUSTOMER`。

| # | 方法与路径 | 鉴权 | 事务语义 | 成功响应 | 主要异常 |
|---|---|---|---|---|---|
| 1 | `GET /api/stores?city=&keyword=` | 公开 | 只读快照 | `200` 城市列表 + 门店摘要 | `400` 关键词超过 80 字符 |
| 2 | `GET /api/stores/{storeId}/menu` | 公开 | 只读快照 | `200` 门店资料 + 两级分类菜单 | `400` 非法 ID、`404` 门店不存在 |
| 3 | `GET /api/cart?storeId=` | 顾客 | 只读、按店隔离 | `200` `CartView` | `404` 门店不存在 |
| 4 | `POST /api/cart/items` | 顾客 | `@Transactional` 行锁合并加购 | `200` 更新后的 `CartView` | `400` 数量不在 1–99、`404` 菜品不存在、`409` 已下架 / 累加超过 99 |
| 5 | `PATCH /api/cart/items/{cartItemId}` | 顾客 | `@Transactional` 归属校验后改量 | `200` 更新后的 `CartView` | `400` 数量非法、`404` 非本人行 |
| 6 | `DELETE /api/cart/items/{cartItemId}` | 顾客 | `@Transactional` 归属校验后删行 | `200` 更新后的 `CartView` | `404` 非本人行 |
| 7 | `DELETE /api/cart?storeId=` | 顾客 | `@Transactional` 清理本店购物车 | `200` 清空后的 `CartView` | `404` 门店不存在 |
| 8 | `GET /api/orders/checkout-preview?storeId=` | 顾客 | `@Transactional(readOnly = true)` | `200` 商品、合计、地址列表与建议默认地址 | `404` 门店不存在 |
| 9 | `POST /api/orders` | 顾客 | `@Transactional` 两步锁单 | `201` `OrderDetail`（`PENDING_PAYMENT`） | `400` 备注超长、`404` 门店/地址、`409` 打烊 / 空车 / 已下架 / 购物车变化 |
| 10 | `GET /api/orders` | 顾客 | 委托成员三 `CustomerOrderService`（只读） | `200` `CustomerOrderSummary[]` | `401` 未登录、`403` 非顾客 |
| 11 | `GET /api/orders/{orderId}` | 顾客 | `@Transactional(readOnly = true)` | `200` `OrderDetail` | `403` 他人订单、`404` 不存在 |
| 12 | `POST /api/orders/{orderId}/pay` | 顾客 | `@Transactional` 条件更新 + 领域事件 | `200` `OrderDetail`（`PAID`） | `400` 付款方式不支持、`403` 非本人、`404` 不存在、`409` 非待付款 |
| 13 | `POST /api/orders/{orderId}/cancel` | 顾客 | `@Transactional` 条件更新 + 领域事件 | `200` `OrderDetail`（`CANCELLED`） | `403` 非本人、`404` 不存在、`409` 非待付款 |

**契约优先流水线。** REST 契约按业务概念拆分为 OpenAPI 分片：`api/openapi/spec/cart.yaml` 与 `api/openapi/spec/order.yaml`；`api/openapi/spec/document.yaml` 负责顶层元数据（规范版本 0.5.0，标题 *QuickBite Realtime Fulfillment and SSE API*）与共享 `cookieAuth`。`GET /api/orders` 保持成员三的 `Customer Orders` 操作（`listCustomerOrders`）与 `CustomerOrderSummary` Schema 不变；成员二在独立的 `Storefront`、`Cart` 与订单写入标签下新增接口。`scripts/bundle-openapi.sh` 确定性地合并为 `api/openapi/openapi.yaml`（`--check` 校验零漂移），Redocly 执行 lint，Orval 生成类型化 `fetch` 端点、TypeScript 模型与 Zod 请求校验至 `frontend/src/shared/api/generated/`。前端仅在 feature 层 `api.ts` 解包信封；页面不得直接导入生成客户端（由 `oxlint` 限制）。

### 2.3 前端架构

| 路由 | 页面 | Feature 视图（`src/features/ordering/`） | URL 查询状态 | 主要数据 |
|---|---|---|---|---|
| `/` | 成员三 `home/HomePage.vue`（为顾客增加“去点餐”卡片 → `/stores`） | — | — | `GET /api/auth/me` |
| `/stores` | `ordering/StoreSearchPage.vue` | `StoreSearchView.vue` | `city`、`keyword`（Zod 校验，可分享） | `GET /api/stores` |
| `/stores/:id` | `ordering/StoreMenuPage.vue` | `StoreMenuView.vue` + `MenuItemCard` + `CartDrawer` | 路径参数 `id` | `GET /api/stores/{id}/menu`、`GET/POST/PATCH/DELETE /api/cart` |
| `/checkout` | `ordering/CheckoutPage.vue` | `CheckoutView.vue` | `storeId` | `GET /api/orders/checkout-preview`、`POST /api/orders` |
| `/pay/:orderId` | `ordering/CashierPage.vue` | `CashierView.vue` | 路径参数 `orderId` | `GET /api/orders/{id}`、`POST /api/orders/{id}/pay`、`POST /api/orders/{id}/cancel` |
| `/orders` | 成员三 `orders/CustomerOrdersPage.vue`（新增付款/取消操作） | 成员三 `CustomerOrdersList.vue` | — | `GET /api/orders`（摘要）、跳转收银台与取消命令 |

点餐 feature 采用扁平目录 `frontend/src/features/ordering/`（`oxlint` 禁止 `features/*` 横向互引，feature 内仅允许相对导入）：

- **`api.ts`** —— 生成端点的薄封装，统一解包 `res.data`；共享会话/认证与顾客订单历史传输分别留在成员三的 `features/auth` 与 `features/customer-orders`。
- **`queries.ts`** —— 带作用域 ID 的层级查询键：`['ordering','stores',{city,keyword}]`、`['ordering','menu',storeId]`、`['ordering','cart',storeId]`、`['ordering','checkout',storeId]`、`['ordering','orders','detail',orderId]`，以及与成员三历史查询共享的 `customerOrdersRoot: ['customer-orders']`；门店作用域查询绝不跨键复用缓存数据。
- **`commands.ts`** —— 所有写命令在成功时直接用服务端响应回填缓存并失效相关键（含 `['customer-orders']`）；收到 `409` 时在通知调用方之前先 `await refetchQueries` 拉取权威状态（`onError` 中实现）。
- **视图与展示组件** —— `StoreSearchView`、`StoreMenuView`、`CheckoutView`、`CashierView`、`CartDrawer`、`MenuItemCard`；复用 `shared/format` 与 `shared/domain/orderStatus`，不再重复实现。
- **`labels.ts`** —— feature 自有双语词典（默认 `EN`，可切换 `中文`）；缓存值不依赖语言，所有标签、徽章、按钮与校验文案在渲染时映射；金额与时间使用 `Intl.NumberFormat` / `Intl.DateTimeFormat` 按语言格式化（CNY）。
- **导航与登录边界** —— feature 不导入 `vue-router`；视图只发出 `OrderingRoute` 路由意图（`{name:'stores'}`、`{name:'store',storeId}`、`{name:'checkout',storeId}`、`{name:'pay',orderId}`、`{name:'orders'}`），由 pages 转为 `router.push`。受保护页面通过成员三共享的 `useCurrentUserQuery` 鉴权并将游客重定向到 `/login?redirect=...`；`features/auth`、壳层账号区与登录页直接复用，不重复实现。
- **健壮性与可访问性** —— 各视图通过 `QbState` 渲染本地化的加载、空、错误、无权限状态；表单使用真实 `<form>` 提交与带 `label` 的原生输入；购物车抽屉为 `aria-modal` 对话框并支持 Esc 关闭；异步按钮通过 UI SDK `Button` 约定处理禁用/等待态。

---

## 3. 与 LDM / PDM 的数据模型对齐

成员二的切片直接映射到成员四逻辑模型（LDM）与物理模型（PDM）中结账域的 3 张规范化表，并只读依赖 4 张上游实体表。

| 数据表 | 在切片中的角色 | 成员二拥有的写操作 | 来自 `V1`–`V3` 的关键列/约束 |
|---|---|---|---|
| `cart_item` | 按门店隔离的购物车行，`(user_id, item_id)` 唯一 | `INSERT`（加购）、`UPDATE quantity/updated_at`（合并或改量）、`DELETE`（删行 / 清空本店） | 主键 `cart_item_id` `AUTO_INCREMENT`；`UNIQUE uq_cart_item_user_item (user_id, item_id)`；`CHECK ck_cart_item_quantity`（1–99）；外键 `user → app_user`、`item → menu_item` |
| `orders` | 订单主记录，内嵌支付状态与收货快照 | `INSERT`（`PENDING_PAYMENT`）、条件 `UPDATE` → `PAID`（写 `payment_method`、`paid_at`）、条件 `UPDATE` → `CANCELLED` | 主键 `order_id` `AUTO_INCREMENT`；`CHECK ck_orders_status`（7 态）；`fk_orders_user`、`fk_orders_store`、`fk_orders_address`（`ON DELETE SET NULL`）；`ck_orders_payment_method_not_blank`、`ck_orders_total_nonnegative`；索引 `idx_orders_user_created`、`idx_orders_store_status_updated`、`idx_orders_store_status_created`、`idx_orders_store_user_status` |
| `order_item` | 锁单时刻生成的不可变明细快照 | 仅 `INSERT`（按购物车行批量写入） | 主键 `order_item_id` `AUTO_INCREMENT`；`fk_order_item_order`（`ON DELETE CASCADE`）；`fk_order_item_item`（`ON DELETE SET NULL`）；`ck_order_item_name_not_blank`、`ck_order_item_price_nonnegative`、`ck_order_item_quantity`；索引 `idx_order_item_order (order_id, order_item_id)` |
| `customer_address` | 只读来源：结算预览与锁单快照的收货人姓名/电话/地址 | —（写入属成员一） | `idx_customer_address_user_default (user_id, is_default DESC, updated_at DESC)` 支撑默认优先列表 |
| `store` | 只读：营业开关校验、门店资料、搜索 | — | `store.is_open`、`city`、`opening_hours` |
| `menu_category` | 只读：菜品门店归属、两级分类树 | — | 自关联 `parent_id`；`idx_menu_category_store_parent_sort` |
| `menu_item` | 只读：当前单价、可售状态、搜索/快照用名称与描述 | — | `price DECIMAL(10,2)`、`is_available`；`idx_menu_item_category_available` |

**符合 3NF 的按店隔离（不冗余 `store_id`）。** `cart_item` 有意不设 `store_id` 列：购物车行的门店由菜品归属推导（`cart_item.item_id → menu_item.category_id → menu_category.store_id`）。所有门店隔离查询都通过关联 `menu_item` 与 `menu_category` 并过滤 `mc.store_id = :storeId` 表达。这消除了“购物车行 `store_id` 与菜品门店不一致”的异常，并让“单店一车”成为查询投影而非冗余状态。

**以快照替代脆弱外键。** 锁单时 `orders` 复制 `contact_name`、`contact_phone` 与 `delivery_address`（`address_line + ", " + city`），`address_id` 保留为可空外键；`order_item` 复制 `item_name` 与 `unit_price`，`item_id` 可空。顾客日后删除地址或商家下架/物理删除菜品，都不会破坏历史订单。`order_item` 有意不存派生列 `line_total`，由 Java 以 `unit_price × quantity` 保留 2 位小数（`HALF_UP`）计算，保持 3NF。

**支付状态内嵌 `orders`。** 不设独立支付表：`orders` 上的 `status`、`payment_method`、`paid_at` 为单一事实来源。付款前 `payment_method` 为 `NULL`；`V2` 只要求其非空白，API 层在写入前将可接受取值收敛为 `CARD`、`WALLET`、`CASH`。

---

## 4. 事务设计

### 4.1 事务边界总览

| 操作 | 入口 | 注解 | 写入表 | 并发控制 | 发布事件 |
|---|---|---|---|---|---|
| 查询本店购物车 | `CartService.getCart` | `@Transactional(readOnly = true)` | — | — | 否 |
| 加购菜品 | `CartService.addItem` | `@Transactional` | `cart_item` | 已有行 `SELECT ... FOR UPDATE`；`UNIQUE (user_id, item_id)` 兜底 | 否 |
| 改量 / 删行 | `CartService.updateItem` / `removeItem` | `@Transactional` | `cart_item` | 归属谓词 `AND user_id = :userId`，受影响行数必须为 1 | 否 |
| 清空本店购物车 | `CartService.clearCart` | `@Transactional` | `cart_item` | 按店作用域 `DELETE ... item_id IN (SELECT ...)` | 否 |
| 结算预览 | `OrderService.getCheckoutPreview` | `@Transactional(readOnly = true)` | — | — | 否 |
| **锁单** | `OrderService.createOrder` | `@Transactional` | `orders`、`order_item`、`cart_item`（经 `CartSettlementPort`） | 购物车行 `FOR UPDATE` + 删除行数一致性校验 | 否 |
| **收银付款** | `OrderStateService.payOrder` | `@Transactional` | `orders` | 单条条件 `UPDATE ... AND status = 'PENDING_PAYMENT'` | 是 —— `OrderStatusChangedEvent(PAID)` |
| **取消未付订单** | `OrderStateService.cancelOrder` | `@Transactional` | `orders` | 单条条件 `UPDATE ... AND status = 'PENDING_PAYMENT'` | 是 —— `OrderStatusChangedEvent(CANCELLED)` |
| 订单历史 / 详情 | 成员三 `CustomerOrderService.listOrders` / `OrderService.getOrder` | `@Transactional(readOnly = true)` | — | 单订单详情先做归属校验 | 否 |

### 4.2 按店隔离购物车事务

**门店推导与读模型。** 购物车行没有门店列，因此 `CartRepository.findItem(itemId)` 关联 `menu_item` 与 `menu_category` 取得菜品所属 `store_id` 与 `is_available`。`CartService.buildView(userId, storeId)` 先读取门店引用（`store_id`、`name`、`is_open`），再读取当前顾客属于该店的全部购物车行：

```sql
SELECT c.cart_item_id, c.item_id, mi.name AS item_name, mi.description, mi.image_url,
       mi.price AS unit_price, mi.is_available, c.quantity
  FROM cart_item c
  JOIN menu_item mi    ON mi.item_id = c.item_id
  JOIN menu_category mc ON mc.category_id = mi.category_id
 WHERE c.user_id = :userId
   AND mc.store_id = :storeId
 ORDER BY c.created_at, c.cart_item_id;
```

行小计、`totalQuantity`、`subtotal` 与 `hasUnavailableItems` 由 Java 按当前菜品价计算，因此购物车始终展示实时价格，并显式标记已下架菜品（`is_available = 0`）。

**行锁保护下的加购合并。** `CartService.addItem` 先校验 `quantity ∈ [1, 99]`（否则 `400`），解析菜品所属门店并拒绝已下架菜品（`409`）。若该顾客已加购过该菜品，则先加行锁：

```sql
SELECT quantity FROM cart_item
 WHERE user_id = :userId AND item_id = :itemId
   FOR UPDATE;
```

- 行存在：服务层累加数量；`merged > 99` 抛 `409` 并回滚。随后的更新仍带归属谓词（`WHERE user_id = :userId AND item_id = :itemId`），且受影响行数必须为 `1`，否则 `409`。
- 行不存在：执行普通 `INSERT`，由数据库级 `UNIQUE (user_id, item_id)` 约束兜底两个并发首次加购。

**归属受控的改量与删除。** `PATCH`/`DELETE /api/cart/items/{cartItemId}` 先经 `findStoreIdForOwnedItem(cartItemId, userId)` 解析该行所属门店（不存在或属他人返回 `404`），再以 `AND user_id = :userId` 执行更新或删除，要求受影响行数为 `1`，最后返回该门店的最新购物车视图。`DELETE /api/cart?storeId=` 删除该顾客在该店菜品上的全部购物车行：

```sql
DELETE FROM cart_item
 WHERE user_id = :userId
   AND item_id IN (
       SELECT mi.item_id
         FROM menu_item mi
         JOIN menu_category mc ON mc.category_id = mi.category_id
        WHERE mc.store_id = :storeId
   );
```

以上方法均在单个本地事务内执行；任何 `CartException`（`400`/`404`/`409`）都会回滚该请求已执行的语句。

### 4.3 两步锁单：结算预览与锁单事务

**第一步 —— 只读结算预览。** 打开 `/checkout` 时调用 `GET /api/orders/checkout-preview?storeId=`，在单个 `@Transactional(readOnly = true)` 快照内完成：读取门店（不存在 `404`）；通过 `CartSettlementPort.loadStoreCart` 读取顾客本店购物车（同上关联查询，不带 `FOR UPDATE`）；计算 `lineTotal`、`totalQuantity`、`totalAmount`、`hasUnavailableItems`；按 `is_default DESC, updated_at DESC, address_id` 列出 `customer_address` 地址；建议默认地址取第一条 `is_default`，否则取第一条地址或 `null`。该接口不写任何表，仅用于确认页展示。

**第二步 —— 原子锁单（`POST /api/orders`，返回 `201 Created`）。** `OrderService.createOrder` 完全运行在一个本地 `@Transactional` 边界内：

```mermaid
sequenceDiagram
  autonumber
  participant U as 结算确认页
  participant S as OrderService
  participant O as OrderRepository
  participant P as CartSettlementPort (CartRepository)
  participant DB as MySQL InnoDB
  U->>S: POST /api/orders {storeId, addressId, remark?}
  S->>S: 校验 ID；备注去空白/空串转 null/≤255
  S->>O: findStore(storeId)
  O->>DB: SELECT ... FROM store WHERE store_id = ?
  S->>S: !is_open → 409
  S->>P: loadStoreCartForUpdate(customerId, storeId)
  P->>DB: SELECT 购物车行 JOIN menu_item/menu_category ... FOR UPDATE
  S->>S: 空车 → 409；任一 !is_available → 409
  S->>O: findAddress(customerId, addressId)
  O->>DB: SELECT ... FROM customer_address WHERE address_id=? AND user_id=?
  S->>S: total = Σ round(unit_price × quantity, 2)，单价取加锁读取值
  S->>O: insertOrder(... PENDING_PAYMENT 快照 ...)
  O->>DB: INSERT INTO orders (...) — 返回自增 order_id
  S->>O: insertOrderItems(orderId, lines)
  O->>DB: 逐行 INSERT INTO order_item (item_id, item_name, unit_price, quantity)
  S->>P: removeStoreCartItems(customerId, storeId)
  P->>DB: DELETE FROM cart_item WHERE user_id=? AND item_id IN (本店菜品)
  S->>S: 删除行数 != 加锁行数 → 409（回滚）
  S-->>U: 201 OrderDetail（PENDING_PAYMENT）
```

1. **请求校验。** `customerId`、`storeId`、`addressId` 必须为正整数（否则 `400`）；`remark` 去除首尾空白，空串转为 `null`，超过 255 字符报 `400`。
2. **门店存在与营业状态。** `findStore(storeId)` 读取 `store_id, name, city, address, phone, opening_hours, is_open`。门店不存在 → `404`；`is_open = 0` → `409 Store is currently closed.`
3. **购物车加锁读取。** `CartSettlementPort.loadStoreCartForUpdate(customerId, storeId)` 委托 `CartRepository.findStoreCartRows(userId, storeId, true)`，在按店购物车关联查询末尾追加 `FOR UPDATE`：

   ```sql
   SELECT c.cart_item_id, c.item_id, mi.name AS item_name, mi.price AS unit_price,
          mi.is_available, c.quantity
     FROM cart_item c
     JOIN menu_item mi    ON mi.item_id = c.item_id
     JOIN menu_category mc ON mc.category_id = mi.category_id
    WHERE c.user_id = :userId
      AND mc.store_id = :storeId
    ORDER BY c.created_at, c.cart_item_id
      FOR UPDATE;
   ```

   结果为空 → `409 Cart is empty for this store.`；任一行 `is_available = 0` → `409 Some items are no longer available.` 由于是锁定读，同一顾客对同一门店的并发锁单会按这些购物车行串行化；快照采用的价格与可售状态都是加锁时观察到的最新已提交值。
4. **地址归属与收货快照。** `findAddress(customerId, addressId)` 同时按 `address_id` 与 `user_id` 过滤，传入他人地址 ID 只会得到 `404 Address not found.`（不泄露跨顾客信息）。快照字段为 `contact_name = recipient_name`、`contact_phone = recipient_phone`、`delivery_address = address_line + ", " + city`。
5. **金额计算。** 对每条加锁行计算 `lineTotal = unitPrice × quantity`（`HALF_UP` 保留 2 位小数），求和得到 `total_amount` 快照。单价来自**当前菜单价**（`mi.price`），不信任客户端传入值。
6. **写入订单主记录。** 单条 `INSERT INTO orders` 写入 `user_id, store_id, address_id, status = 'PENDING_PAYMENT', contact_name, contact_phone, delivery_address, remark, total_amount, payment_method = NULL, paid_at = NULL, created_at = NOW(), updated_at = NOW()`，通过 `GeneratedKeyHolder` 取回自增 `order_id`。
7. **写入明细快照。** 对每条加锁购物车行执行一次 `INSERT INTO order_item (order_id, item_id, item_name, unit_price, quantity)`，保存菜品 ID（可空外键）、菜名、单价、数量；按设计不存 `line_total` 列。
8. **清空本店购物车并校验行数。** 调用 `CartSettlementPort.removeStoreCartItems(customerId, storeId)` 删除该顾客本店购物车行；若 `removed != lines.size()`，抛出 `409 Cart changed during checkout. Please review your cart and try again.`，整个事务回滚。
9. **返回结果。** 事务提交前通过 `findDetail(orderId)` 重新读取已写入的订单（主记录关联 `store.name`，明细按 `order_item_id` 排序），以 `201` 返回。

**并发正确性说明。**

- *同一顾客同一门店的两次并发锁单：* 双方都执行 `FOR UPDATE` 关联查询，先到者持有行锁，后到者阻塞；先到者提交（购物车行已删除）后，后到者的锁定读观察到空结果并返回 `409 Cart is empty for this store.`，不会产生重复订单。InnoDB 默认 `REPEATABLE READ` 下，锁定读读取最新已提交版本而不是旧快照。
- *锁单在加锁读与删除之间发生并发加购：* 加购同一菜品会在已锁行上等待；加购全新菜品行可能插入成功，但最终 `DELETE` 会删除 `lines.size() + 1` 行，行数不一致触发 `409` 并回滚，回滚同时恢复该事务删除的原购物车行。除被拒绝/成功的加购本身外，购物车保持顾客原状。
- *菜品被并发下架或调价：* 锁定读会看到并发更新提交后的状态；已下架菜品使锁单以 `409` 失败，调价则体现在快照单价中。
- *任一步骤失败：* `orders` 插入、`order_item` 插入与 `cart_item` 删除处于同一事务，任何异常都整体回滚——不存在“已提交订单但购物车未清空”或“购物车已清空但没有订单”的中间状态。
- *锁单不发布事件：* 此时订单仍未支付（`PENDING_PAYMENT`），商家不应收到通知；锁单事务不发布任何领域事件。

### 4.4 收银付款与取消未付订单事务

两条状态流转统一放在 `OrderStateService`（`modules.order` 根包），遵循同一模式：校验 ID、规范化输入、校验归属、执行单条条件 `UPDATE`、检查受影响行数、在尚未提交的事务内发布领域事件、返回最新 `OrderDetail`。

**付款方式规范化（API 层）。** `POST /api/orders/{orderId}/pay` 要求 `paymentMethod` 非空；服务层去空白并转大写，仅接受 `CARD`、`WALLET`、`CASH`（否则 `400 Unsupported payment method.`）。数据库列仍为“非空白 `VARCHAR(32)`”，Schema 保持弹性，公开 API 则形成封闭取值域。

**归属预检查。** `findOwnership(orderId)` 读取 `orders` 的 `user_id, store_id, status`：订单不存在 → `404 Order not found.`；属于其他顾客 → `403 Order access denied.`；否则直接复用其 `store_id` 作为事件载荷，无需二次查询。

**付款事务（`PENDING_PAYMENT → PAID`）。**

```sql
UPDATE orders
   SET status = 'PAID',
       payment_method = :paymentMethod,
       paid_at = NOW(),
       updated_at = NOW()
 WHERE order_id = :orderId
   AND user_id = :userId
   AND status = 'PENDING_PAYMENT';
```

受影响行数必须等于 `1`，否则抛出 `409 Order is not awaiting payment.` 并回滚。状态、付款方式与付款时间在同一条语句写入，保证不会出现 `PAID` 但 `payment_method` 或 `paid_at` 为空的订单。

**取消事务（`PENDING_PAYMENT → CANCELLED`）。**

```sql
UPDATE orders
   SET status = 'CANCELLED',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND user_id = :userId
   AND status = 'PENDING_PAYMENT';
```

受影响行数必须等于 `1`，否则抛出 `409 Only unpaid orders can be cancelled.`。订单一经 `PAID`，该谓词永远无法命中，从而在 SQL 层直接落实“付款后不可取消”，无需额外 `SELECT`。

**并发与幂等语义。** 付款/取消路径不显式使用 `SELECT ... FOR UPDATE`：单条条件 `UPDATE` 就是串行化点，InnoDB 在评估谓词时对目标行加排他锁。若同一订单上付款与取消（或两次付款、重复点击）并发，只有一个语句能命中 `status = 'PENDING_PAYMENT'` 并提交；其余均影响 0 行、收到 `409` 且不发布事件。调用方据此重新拉取订单快照，而不是盲目重试。

**提交后事件解耦。** 条件更新成功后（仍在事务内），服务发布：

```java
new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.PAID.name(), Instant.now())
// 或
new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.CANCELLED.name(), Instant.now())
```

订单模块（含 `OrderStateService`）对 `SseHub` 零编译期依赖。成员三在 `modules.delivery.internal` 中的 `SseNotificationListener` 声明：

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
public void onOrderStatusChanged(OrderStatusChangedEvent event)
```

效果：

- 事务回滚时监听器不会执行——不会向任何客户端发出“已付款”的幽灵信号。
- 事务提交后，监听器把 `order-status` 事件（`{orderId, storeId, status, occurredAt}`）推送到顾客订单频道（`PAID` 与 `CANCELLED` 均推送），并在 `PAID` 时额外推送到商家门店频道（商家可见状态集：`PAID`、`PREPARING`、`READY`、`DELIVERING`、`DELIVERED`）；因此付款提交后商家订单看板立即刷新，而 `CANCELLED` 仅通知顾客。
- 顾客收银台/订单页依靠本次 `200` 响应更新自身界面；SSE 负责同步其他标签页与成员三的追踪视图。

### 4.5 读路径查询设计

- **结算预览**：一次门店查询、一次购物车关联查询、一次地址列表查询——三次只读，无写入，包在只读事务中。
- **订单历史（`GET /api/orders`）**：原样保留成员三的 `CustomerOrderService` / `CustomerOrderRepository` 摘要查询，删除成员二重复实现的列表查询（`OrderService.listOrders` / `OrderRepository.listByUser`）。`OrderController` 将列表请求委托给 `CustomerOrderService.listOrders(customerId)`，返回按 `created_at DESC, order_id DESC` 排序（命中 `idx_orders_user_created`）的 `CustomerOrderSummaryView[]`。
- **单订单详情（`GET /api/orders/{orderId}`）**：先做归属校验（区分 `404` 与 `403`），再以一次明细查询（`ORDER BY order_item_id`）组装主记录与明细。`getOrder` 与锁单/付款响应共用 `OrderDetail`，收银台与结算流程只维护一个模型；成员三的订单历史卡片继续使用更轻量的 `CustomerOrderSummary`。
- **门店搜索（`GET /api/stores`）**：`city` 精确过滤；`keyword` 去空白、限长 80 字符、转小写并转义 `%`/`_` 后构造 `LIKE`。关键词匹配 `store.name`、`cuisine_type`、`description`，或通过 `EXISTS` 半连接匹配该店任一可售菜品（`menu_item` 关联 `menu_category`），避免 `LEFT JOIN` 造成门店重复行。`available_dish_count` 用相关 `COUNT(*)` 子查询；排序为营业中优先（`is_open DESC, store_id`）。随后对命中门店 ID 批量查询可售菜品名称，每店最多取 3 个不同命中菜名展示。`cities` 来自 `SELECT DISTINCT city FROM store ORDER BY city`。
- **门店菜单（`GET /api/stores/{storeId}/menu`）**：先读门店资料（不存在 `404`）；分类按 `sort_order, category_id`、菜品按 `category_id, item_id` 查询后在内存组装为带 `parentId` 的两级结构——无论菜单多大都只需两次查询。

---

## 5. 异常处理与前端一致性契约

| 失败场景 | HTTP / 业务码 | 后端行为 | 前端行为 |
|---|---|---|---|
| 非法/缺失 ID、畸形 JSON、数量不在 1–99、备注超过 255、不支持的付款方式 | `400 / 40000` | `CartException.badRequest` / `OrderException.badRequest` / 控制器对不可读或缺失参数的 `@ExceptionHandler` | 通过 `errorText(...)` 本地化提示，用户修正输入 |
| 未登录 | `401 / 40100` | `AuthService.requireCurrentUser` | 受保护点餐页面通过共享 `useCurrentUserQuery` 鉴权并重定向 `/login?redirect=...`；写操作提示“登录已过期” |
| 非顾客角色或访问他人订单 | `403 / 40300` | `requireCustomerId` / `OrderException.forbidden` | 展示仅限顾客提示并可“切换账号”；订单详情展示无权限错误 |
| 门店、菜品、购物车行、地址或订单不存在 | `404 / 40400` | `notFound(...)` | 展示专用“未找到”状态并提供返回门店/订单的导航 |
| 门店打烊、空车、菜品下架、累加超 99、锁单期间购物车变化、付款/取消失败 | `409 / 40900` | `conflict(...)` → 事务回滚 | `commands.ts` 在拒绝 Promise **之前**先重新拉取相关查询（`cart`、`checkoutPreview`、`orderDetail`、共享 `['customer-orders']`），页面随后展示本地化“数据已刷新”提示与最新状态 |

前端与后端保持同一不变量：`409` 绝不基于陈旧数据展示。例如另一标签页先清空了购物车，顾客在 `/checkout` 提交时 `POST /api/orders` 冲突会触发 `checkout-preview` 重取，视图随即切换到“购物车为空”状态；`/pay/:orderId` 收到 `409` 时会重取订单详情，收银台立即切换为实际的 `PAID` / `CANCELLED` 面板。

---

## 6. 验证与测试证据

### 6.1 后端

`./mvnw verify`（Java 21、Spring Boot 3.5）执行结果 `BUILD SUCCESS`：**共运行 177 个测试，0 失败、0 错误、18 跳过**，Spotless 检查通过，Checkstyle **0 违规**。ArchUnit 套件 `architecture.ModuleArchitectureTest` 运行 11 条架构规则全部通过，确认 `internal` 封装、模块依赖无环与写表归属。

| 测试类 | 用例数 | 关注点 |
|---|---|---|
| `modules.cart.internal.CartServiceTest` | 14 | 按店读模型、数量校验、行锁累加、99 上限冲突、归属校验、清空 |
| `modules.cart.internal.CartControllerTest` | 7 | HTTP 状态/信封映射、鉴权与角色守卫、非法请求处理 |
| `modules.order.OrderStateServiceTest` | 8 | 付款/取消条件更新、归属 `403`/`404`、非待付款冲突、事件载荷发布 |
| `modules.order.internal.OrderServiceTest` | 13 | 锁单步骤与快照、空车/下架/打烊冲突、地址归属、删除行数不一致回滚、结算预览 |
| `modules.order.internal.OrderControllerTest` | 8 | 锁单 `201`、预览、委托成员三订单摘要列表、详情、付款/取消信封映射 |
| `modules.order.internal.StorefrontServiceTest` | 7 | 关键词规范化/转义、命中菜品数量上限、菜单分组、参数校验 |
| `modules.order.internal.StorefrontControllerTest` | 3 | 公开只读点餐门面接口 |
| `persistence.OrderingFlowIntegrationTest` | 4（本环境跳过） | 依赖 MySQL：按店隔离与数量规则；锁单快照/价格/清车与付款；取消与跨顾客访问；点餐搜索与菜单 |

`OrderingFlowIntegrationTest` 由 `@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")` 守卫。当前云端沙箱没有 MySQL 8.4 / Docker，因此被跳过（仅参与编译）；CI 的 `integration-test` 任务会在真实 MySQL 容器上执行（`make backend-it`）。

### 6.2 前端

`npm run verify` 全部通过：`oxfmt --check`、`oxlint`（0 警告 0 错误，含全部 feature/pages 导入边界规则）、`vue-tsc --noEmit` + Node tsconfig、Vitest、`vite build`。

| 测试文件 | 用例数 | 关注点 |
|---|---|---|
| `src/features/ordering/ordering.test.ts` | 5 | 门店搜索渲染与筛选/导航事件；搜索错误态；结算提交发送 `{storeId, addressId, remark}` 并发出 `pay` 意图；锁单 `409` 先重取预览再报告；收银台按所选方式付款并展示付款成功态 |
| `src/features/customer-orders/components/CustomerOrdersList.test.ts` | 4 | 保留成员三历史渲染/空态/401 用例；待付款订单展示“去支付 / 取消订单”并发出对应事件 |
| `src/app/App.test.ts` | 4 | 成员三壳层 + 工作区首页 EN→中文切换、`/health`、未知路径重定向、已登录顾客进入 `/orders` |

全量结果：**15 个测试文件、90 个用例全部通过**。生产构建成功并生成 `dist/`。

### 6.3 契约与生成客户端

- `scripts/bundle-openapi.sh --check` —— 合并产物 `api/openapi/openapi.yaml` 与分片保持同步。
- `redocly lint api/openapi/openapi.yaml` —— 校验通过，无错误。
- Orval 生成完成：`frontend/src/shared/api/generated/` 保留成员三的 `customer-orders` 端点，并新增 `storefront`、`cart`、点餐 `orders` 端点及模型（`Cart`、`CartItem`、`CheckoutPreview`、`OrderDetail`、`OrderLine`、`StoreMenu`、`StoreSearchResult` 等），分别经 `features/ordering/api.ts` 与成员三的 `features/customer-orders/api.ts` 解包使用。

---

## 7. 与成员二交付要求的对应关系

| 课程对成员二的要求 | 落地位置 |
|---|---|
| 两步锁单：地址 / 菜品 / 价格快照 | `modules.order.internal.OrderService.createOrder` + `CartSettlementPort`；`orders` 快照列、`order_item.item_name/unit_price`；集成场景 `lockOrderSnapshotsPricesClearsCartAndPaySucceeds` |
| 收银支付事务 | `modules.order.OrderStateService.payOrder` / `cancelOrder`；条件 `UPDATE ... AND status = 'PENDING_PAYMENT'`；`OrderStatusChangedEvent` + 提交后监听 |
| 四个点餐自有路由、首页入口、历史操作与按店隔离购物车抽屉 | `frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage}.vue`、`features/ordering/*`；成员三 `pages/home/HomePage.vue` 与 `pages/orders/CustomerOrdersPage.vue` 的增量扩展 |
| 门店点餐与收银架构及事务设计报告 | 本节英文版与中文对照版 |
| 双语界面与契约卫生 | `features/ordering/labels.ts`（默认 EN / 中文）、Zod 校验 URL 筛选、统一信封、OpenAPI 分片 + Orval 客户端 |

**关键实现文件**

| 区域 | 文件 |
|---|---|
| Cart 模块 | `backend/src/main/java/com/quickbite/modules/cart/{CartLine,CartSettlementPort}.java`；`cart/internal/{CartController,CartService,CartRepository,CartException,CartView,CartItemView,CartItemAddRequest,CartItemUpdateRequest}.java` |
| Order 模块 | `order/{OrderDetail,OrderLine,OrderStateService}.java`；`order/internal/{OrderController,OrderService,OrderRepository,OrderException,CreateOrderRequest,PayOrderRequest,CheckoutItemView,CheckoutPreviewView,AddressOptionView,StorefrontController,StorefrontService,StorefrontRepository,StorefrontException,StoreProfileView,StoreSummaryView,StoreSearchView,MenuItemView,MenuCategoryView,StoreMenuView}.java`；保留成员三的 `{CustomerOrderRepository,CustomerOrderService,CustomerOrderSummaryView}.java` |
| 后端测试 | `modules/cart/internal/{CartServiceTest,CartControllerTest}.java`；`modules/order/OrderStateServiceTest.java`；`modules/order/internal/{OrderServiceTest,OrderControllerTest,StorefrontServiceTest,StorefrontControllerTest}.java`；`persistence/OrderingFlowIntegrationTest.java` |
| API 契约 | `api/openapi/spec/{cart.yaml,order.yaml,document.yaml}`；合并产物 `api/openapi/openapi.yaml`；生成客户端 `frontend/src/shared/api/generated/**` |
| 前端 | `frontend/src/features/ordering/*`；`frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage,navigation.ts}`；`pages/home/HomePage.vue`、`pages/orders/CustomerOrdersPage.vue`、`features/customer-orders/{labels.ts,components/CustomerOrdersList.vue}` 的集成扩展；`frontend/src/app/router.ts`；保留成员三的 `frontend/src/app/App.test.ts` |
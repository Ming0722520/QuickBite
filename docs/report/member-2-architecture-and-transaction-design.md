# QuickBite Report — Architecture & Transaction Design

**Member 2 · Store Ordering & Cashier**  
English (formal submission version) · [简体中文对照版](./member-2-architecture-and-transaction-design.zh-CN.md)

> This section documents the vertical slice owned by Member 2 in the
> `awu123-create/QuickBite` repository (baseline `eb6b9d3`): the customer
> journey **store/dish search → store menu & per-store isolated cart →
> checkout confirmation & order lock (`PENDING_PAYMENT`) → cashier payment
> (`PAID`) → resume-pay / cancel unpaid orders (`CANCELLED`) from history**.
> Member 3's workspace home (`/`), shared auth shell (`/login`) and customer
> order history (`/orders`) are reused rather than duplicated: Member 2 only
> adds the ordering entry card and pay/cancel actions on those existing
> surfaces. This report covers the backend `cart` and `order` modules, the
> four ordering-owned frontend routes, the OpenAPI contract and generated
> client, and the two-step lock and payment transaction design that maps onto
> Member 4's LDM/PDM.

---

## 1. Scope and Ownership

### 1.1 Assigned Responsibilities

| Dimension | Member 2 responsibility | Implementation evidence |
|---|---|---|
| Frontend routes (ordering flow) | `/stores`, `/stores/:id`, `/checkout`, `/pay/:orderId`; `/` entry card and `/orders` pay/cancel actions integrated into Member 3's pages | `frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage}.vue`; `pages/home/HomePage.vue` & `pages/orders/CustomerOrdersPage.vue` integration |
| Backend modules | `CartController`, `OrderController`, shared `OrderStateService` | `modules.cart.internal.CartController`, `modules.order.internal.OrderController`, `modules.order.OrderStateService` |
| Primary write tables (3) | `cart_item` (cart module); `orders` (create, `PAID`, `CANCELLED`) and `order_item` (order module) | `CartRepository` writes `cart_item` only; `OrderRepository` writes `orders` / `order_item` only |
| Two-step order lock | Address / item / price snapshots written atomically and the store-scoped cart cleared in one local `@Transactional` method | `OrderService.createOrder(...)` + `CartSettlementPort` |
| Cashier payment transactions | Conditional `PENDING_PAYMENT → PAID` with `payment_method` and `paid_at`; conditional `PENDING_PAYMENT → CANCELLED`; post-commit domain events | `OrderStateService.payOrder(...)`, `OrderStateService.cancelOrder(...)` |
| Contract & client | OpenAPI fragments `cart.yaml` / `order.yaml`, bundled spec, Orval-generated typed client | `api/openapi/spec/{cart,order}.yaml`, `frontend/src/shared/api/generated/**` |

### 1.2 Explicitly Outside the Boundary

- **Post-`PAID` fulfilment transitions** (`PAID → PREPARING → READY → DELIVERING → DELIVERED`) belong to Member 3. Member 2 never writes those states; `payOrder` stops at `PAID`.
- **Master-data writes** to `app_user`, `customer_address`, `store`, `merchant_store`, `menu_category`, and `menu_item` belong to Member 1. Member 2 only reads `customer_address`, `store`, `menu_category`, and `menu_item` for snapshots and storefront display.
- **No `payment` table, no post-payment cancellation, no refunds**: `orders` embeds `payment_method` and `paid_at`, and only `PENDING_PAYMENT` orders satisfy the cancellation predicate.
- **Workspace home, shared auth shell and customer order history** (`/`, `/login`, `/orders`, `features/auth`, `features/customer-orders`) are owned by Member 3. Member 2 keeps those files intact and only extends the home page with an ordering entry and the history page with pay/cancel actions.
- **No direct SSE dependency**: the order module publishes `OrderStatusChangedEvent` through Spring's `ApplicationEventPublisher`; `SseNotificationListener` (Member 3) performs the actual `SseHub` broadcast after transaction commit.

---

## 2. Architecture Overview

### 2.1 Backend Module Structure and Dependency Rules

The backend follows the repository-wide rule that each domain module exposes only a minimal root contract while all controllers, services, repositories, and view records stay inside `modules.<module>.internal`. For Member 2:

| Package | Public (cross-module) contract | Internal implementation | Tables read (read-only) | Tables written |
|---|---|---|---|---|
| `com.quickbite.modules.cart` | `CartLine`, `CartSettlementPort` | `CartController`, `CartService`, `CartRepository`, `CartView`, `CartItemView`, `CartItemAddRequest`, `CartItemUpdateRequest`, `CartException` | `store`, `menu_item`, `menu_category` | **`cart_item`** |
| `com.quickbite.modules.order` | `OrderStatus`, `OrderDetail`, `OrderLine`, `OrderStateService`, `OrderStatusChangedEvent`, `OrderFulfillmentTransitions`, `OrderStatusSignal` | `OrderController`, `OrderService`, `OrderRepository`, `StorefrontController`, `StorefrontService`, `StorefrontRepository`, request/response records, `OrderException`, `StorefrontException`; Member 3's `CustomerOrderRepository`, `CustomerOrderService`, `CustomerOrderSummaryView` are preserved | `store`, `menu_category`, `menu_item`, `customer_address` | **`orders`**, **`order_item`** |

Two decisions define the module boundary:

1. **Cart settlement port instead of cross-module SQL writes.** The order-locking transaction must read the customer's store cart under row locks and delete exactly those rows, yet `cart_item` writes are owned exclusively by `modules.cart`. `CartSettlementPort` (in the `cart` root package) exposes `loadStoreCart`, `loadStoreCartForUpdate`, and `removeStoreCartItems`. `CartRepository` implements the port using the same `JdbcClient` connection and therefore participates in the caller's active transaction; no new transaction is started inside the port. The dependency direction is strictly `order → cart` (acyclic); `cart` has no reference to `order`.
2. **Storefront read-only facade inside `order.internal`.** In the baseline repository, Member 1's `store`, `menu`, and `address` modules are not yet present. To keep the ordering routes and the `/stores` entry functional without creating empty placeholder modules or writing another member's tables, `StorefrontController` / `StorefrontService` / `StorefrontRepository` provide public `GET /api/stores` and `GET /api/stores/{storeId}/menu` endpoints using `SELECT`-only SQL against `store`, `menu_category`, and `menu_item`. This is an explicitly read-only adapter: it owns no writes and can later be relocated behind Member 1's modules without changing the HTTP contract or the database schema.

```mermaid
flowchart LR
  subgraph WEB["Vue 3 SPA — frontend/src"]
    PAGES["pages/ordering/*.vue<br/>4 ordering pages"]
    FEAT["features/ordering<br/>api · queries · commands · views · labels"]
    GEN["shared/api/generated<br/>Orval typed client"]
    PAGES --> FEAT --> GEN
  end

  subgraph API["Spring Boot 3.5 — com.quickbite"]
    SF["order.internal<br/>StorefrontController / Service / Repository<br/>(read-only)"]
    CC["cart.internal<br/>CartController → CartService → CartRepository"]
    OC["order.internal<br/>OrderController → OrderService"]
    OSS["order.OrderStateService"]
    PORT["cart.CartSettlementPort<br/>(public contract)"]
    OR["order.internal.OrderRepository"]
    OC --> PORT
    OC --> OR
    OSS --> OR
    CC -. implements .-> PORT
  end

  GEN -->|"GET /api/stores, /api/stores/{id}/menu"| SF
  GEN -->|"/api/cart/**"| CC
  GEN -->|"/api/orders/**"| OC

  subgraph DB["MySQL 8.4"]
    CART[("cart_item")]
    ORD[("orders")]
    ITEM[("order_item")]
    READ[("store · menu_category · menu_item · customer_address<br/>SELECT only")]
  end

  CC -->|"writes"| CART
  OR -->|"writes"| ORD
  OR -->|"writes"| ITEM
  CC -->|"SELECT JOIN"| READ
  OR -->|"SELECT"| READ
  SF -->|"SELECT"| READ
```

The rule set is mechanically enforced: `ModuleArchitectureTest` (ArchUnit) verifies `internal` encapsulation, an acyclic module graph, and exclusive SQL write ownership across all 13 tables; `CartRepository` never references `orders`/`order_item`, and `OrderRepository` never issues `INSERT`/`UPDATE`/`DELETE` against `cart_item`.

### 2.2 REST Contract and Unified Envelope

Every JSON endpoint returns the standard envelope `{ "code": 0, "message": "ok", "data": ... }`; business failures return the matching HTTP status with a non-zero code: `40000` validation/format, `40100` unauthenticated, `40300` wrong role or non-owner access, `40400` missing resource, `40900` state/concurrency conflict. All cart, checkout-preview, order, cashier, and cancellation endpoints call `AuthService.requireCustomerId(session)`, which enforces both an authenticated session and the `CUSTOMER` role.

| # | Method & path | Auth | Transaction semantics | Success | Principal error cases |
|---|---|---|---|---|---|
| 1 | `GET /api/stores?city=&keyword=` | Public | Read-only snapshot | `200` cities + store summaries | `400` keyword > 80 chars |
| 2 | `GET /api/stores/{storeId}/menu` | Public | Read-only snapshot | `200` store profile + two-level categories | `400` invalid id, `404` store |
| 3 | `GET /api/cart?storeId=` | Customer | Read-only, store-scoped | `200` `CartView` | `404` store |
| 4 | `POST /api/cart/items` | Customer | `@Transactional` upsert with row lock | `200` updated `CartView` | `400` qty outside 1–99, `404` item, `409` unavailable / merged > 99 |
| 5 | `PATCH /api/cart/items/{cartItemId}` | Customer | `@Transactional` ownership-scoped update | `200` updated `CartView` | `400` qty, `404` not owned |
| 6 | `DELETE /api/cart/items/{cartItemId}` | Customer | `@Transactional` ownership-scoped delete | `200` updated `CartView` | `404` not owned |
| 7 | `DELETE /api/cart?storeId=` | Customer | `@Transactional` store-scoped clear | `200` empty `CartView` | `404` store |
| 8 | `GET /api/orders/checkout-preview?storeId=` | Customer | `@Transactional(readOnly = true)` | `200` items, totals, address options, default address | `404` store |
| 9 | `POST /api/orders` | Customer | `@Transactional` two-step order lock | `201` `OrderDetail` (`PENDING_PAYMENT`) | `400` invalid remark, `404` store/address, `409` closed / empty cart / unavailable / cart changed |
| 10 | `GET /api/orders` | Customer | Delegates to Member 3's `CustomerOrderService` (`readOnly`) | `200` `CustomerOrderSummary[]` | `401` not signed in, `403` non-customer |
| 11 | `GET /api/orders/{orderId}` | Customer | `@Transactional(readOnly = true)` | `200` `OrderDetail` | `403` other customer's order, `404` missing |
| 12 | `POST /api/orders/{orderId}/pay` | Customer | `@Transactional` conditional update + event | `200` `OrderDetail` (`PAID`) | `400` unsupported method, `403` non-owner, `404` missing, `409` not awaiting payment |
| 13 | `POST /api/orders/{orderId}/cancel` | Customer | `@Transactional` conditional update + event | `200` `OrderDetail` (`CANCELLED`) | `403` non-owner, `404` missing, `409` not unpaid |

**Contract-first pipeline.** The REST contract is authored as concept-scoped OpenAPI fragments — `api/openapi/spec/cart.yaml` and `api/openapi/spec/order.yaml` — while `api/openapi/spec/document.yaml` owns the top-level metadata (spec v0.5.0, *QuickBite Realtime Fulfillment and SSE API*) and the shared `cookieAuth` scheme. `GET /api/orders` keeps Member 3's `Customer Orders` operation (`listCustomerOrders`) and `CustomerOrderSummary` schema unchanged; Member 2 adds `Storefront`, `Cart`, and ordering/write operations under separate tags. `scripts/bundle-openapi.sh` deterministically bundles them into `api/openapi/openapi.yaml` (`--check` verifies zero drift), Redocly lints the bundle, and Orval generates typed `fetch` endpoints, TypeScript models, and Zod schemas under `frontend/src/shared/api/generated/`. The frontend feature layer unwraps the envelope in its own `api.ts`; pages never import generated code directly (enforced by `oxlint`).

### 2.3 Frontend Architecture

| Route | Page | Feature view (`src/features/ordering/`) | URL query state | Primary data |
|---|---|---|---|---|
| `/` | Member 3's `home/HomePage.vue` (adds a customer "Order food" card → `/stores`) | — | — | `GET /api/auth/me` |
| `/stores` | `ordering/StoreSearchPage.vue` | `StoreSearchView.vue` | `city`, `keyword` (validated with Zod, shareable) | `GET /api/stores` |
| `/stores/:id` | `ordering/StoreMenuPage.vue` | `StoreMenuView.vue` + `MenuItemCard` + `CartDrawer` | path param `id` | `GET /api/stores/{id}/menu`, `GET/POST/PATCH/DELETE /api/cart` |
| `/checkout` | `ordering/CheckoutPage.vue` | `CheckoutView.vue` | `storeId` | `GET /api/orders/checkout-preview`, `POST /api/orders` |
| `/pay/:orderId` | `ordering/CashierPage.vue` | `CashierView.vue` | path param `orderId` | `GET /api/orders/{id}`, `POST /api/orders/{id}/pay`, `POST /api/orders/{id}/cancel` |
| `/orders` | Member 3's `orders/CustomerOrdersPage.vue` (pay/cancel actions added) | Member 3's `CustomerOrdersList.vue` | — | `GET /api/orders` (summary), pay navigation & cancel mutation |

The ordering feature lives in a single flat folder, `frontend/src/features/ordering/`, because `oxlint` forbids lateral imports across `features/*` and requires relative intra-feature imports:

- **`api.ts`** — thin transport wrappers over the generated ordering endpoints that unwrap `res.data`; shared session/auth and customer order history transports remain in Member 3's `features/auth` and `features/customer-orders`.
- **`queries.ts`** — hierarchical query keys that always embed scope IDs: `['ordering','stores',{city,keyword}]`, `['ordering','menu',storeId]`, `['ordering','cart',storeId]`, `['ordering','checkout',storeId]`, `['ordering','orders','detail',orderId]`, plus `customerOrdersRoot: ['customer-orders']` shared with Member 3's history query. Store-scoped queries never reuse cached data across keys.
- **`commands.ts`** — mutations that write the server response straight into the cache on success, invalidate affected keys (including `['customer-orders']`), and on `409` refetch the authoritative query **before** the error is surfaced to the UI (`onError` awaits `refetchQueries`).
- **Views & presentational pieces** — `StoreSearchView`, `StoreMenuView`, `CheckoutView`, `CashierView`, `CartDrawer`, `MenuItemCard`; shared `shared/format` and `shared/domain/orderStatus` helpers are reused rather than duplicated.
- **`labels.ts`** — the feature-owned bilingual dictionary (`EN` default, `中文` toggle); cached server values are locale-independent and every label, badge, button, and validation message is mapped at render time. Plain `Intl.NumberFormat` / `Intl.DateTimeFormat` render CNY amounts and timestamps for both locales.
- **Navigation & auth boundaries** — features never import `vue-router`; views emit `OrderingRoute` intents (`{name:'stores'}`, `{name:'store',storeId}`, `{name:'checkout',storeId}`, `{name:'pay',orderId}`, `{name:'orders'}`) and pages translate them into `router.push` calls. Protected pages gate through Member 3's shared `useCurrentUserQuery` and redirect guests to `/login?redirect=...`; `features/auth`, the shell account bar and the login page are reused unchanged.
- **Resilience & accessibility** — every view renders localized loading, empty, error, and forbidden states via `QbState`; forms use real `<form>` submit semantics and labelled native inputs; the cart drawer is an `aria-modal` dialog with Escape-to-close; async actions disable or track pending state through the UI SDK `Button` contract.

---

## 3. Data Model Alignment with the LDM / PDM

Member 2's slice maps directly onto the three normalized checkout-domain tables of Member 4's logical and physical models, and reads four upstream entities without modifying them.

| Table | Role in this slice | Write operations owned by Member 2 | Key columns / constraints from `V1`–`V3` |
|---|---|---|---|
| `cart_item` | Per-store isolated cart line, one row per `(user_id, item_id)` | `INSERT` (add), `UPDATE quantity/updated_at` (merge or set), `DELETE` (line / store clear) | PK `cart_item_id` `AUTO_INCREMENT`; `UNIQUE uq_cart_item_user_item (user_id, item_id)`; `CHECK ck_cart_item_quantity` (1–99); FKs `user → app_user`, `item → menu_item` |
| `orders` | Order header with embedded payment state and delivery snapshots | `INSERT` (`PENDING_PAYMENT`), conditional `UPDATE` → `PAID` (with `payment_method`, `paid_at`), conditional `UPDATE` → `CANCELLED` | PK `order_id` `AUTO_INCREMENT`; `CHECK ck_orders_status` (7 states); `fk_orders_user`, `fk_orders_store`, `fk_orders_address` (`ON DELETE SET NULL`); `ck_orders_payment_method_not_blank`, `ck_orders_total_nonnegative`; indexes `idx_orders_user_created`, `idx_orders_store_status_updated`, `idx_orders_store_status_created`, `idx_orders_store_user_status` |
| `order_item` | Immutable line snapshot at lock time | `INSERT` only (batch of cart lines) | PK `order_item_id` `AUTO_INCREMENT`; `fk_order_item_order` (`ON DELETE CASCADE`); `fk_order_item_item` (`ON DELETE SET NULL`); `ck_order_item_name_not_blank`, `ck_order_item_price_nonnegative`, `ck_order_item_quantity`; index `idx_order_item_order (order_id, order_item_id)` |
| `customer_address` | Read-only source of recipient name/phone and address for the checkout preview and snapshot | — (Member 1 owns writes) | `idx_customer_address_user_default (user_id, is_default DESC, updated_at DESC)` supports default-first listing |
| `store` | Read-only: open/closed check, storefront profiles, search | — | `store.is_open`, `city`, `opening_hours` |
| `menu_category` | Read-only: store ownership of dishes, two-level category tree | — | self-reference `parent_id`; `idx_menu_category_store_parent_sort` |
| `menu_item` | Read-only: current price, availability, name/description for search and snapshots | — | `price DECIMAL(10,2)`, `is_available`; `idx_menu_item_category_available` |

**3NF-consistent store isolation without a redundant `store_id`.** `cart_item` intentionally has no `store_id` column: a cart line belongs to the store of its dish (`cart_item.item_id → menu_item.category_id → menu_category.store_id`). Store scoping is therefore always expressed as a join to `menu_item` and `menu_category` filtered by `mc.store_id = :storeId`. This eliminates the possibility of a cart row whose `store_id` disagrees with its dish, and makes the "one cart per store" UX a projection rather than denormalized state.

**Snapshots instead of fragile foreign keys.** At lock time, `orders` copies `contact_name`, `contact_phone`, and `delivery_address` (`address_line + ", " + city`), while `address_id` remains a nullable FK; `order_item` copies `item_name` and `unit_price`, while `item_id` remains nullable. Deleting an address or a discontinued dish later never corrupts order history. `line_total` is deliberately not stored in `order_item`; it is derived in Java as `unit_price × quantity` scaled to 2 decimals (`HALF_UP`), keeping derived data out of the table.

**Payment state in `orders`.** There is no separate payment table: `status`, `payment_method`, and `paid_at` on `orders` are the single source of truth. `payment_method` is `NULL` until payment and constrained only to be non-blank by `V2`; the API layer narrows the accepted domain to `CARD`, `WALLET`, and `CASH` before writing.

---

## 4. Transaction Design

### 4.1 Transaction Boundary Matrix

| Operation | Entry point | Annotation | Tables written | Concurrency control | Emits event |
|---|---|---|---|---|---|
| Read store cart | `CartService.getCart` | `@Transactional(readOnly = true)` | — | — | No |
| Add cart item | `CartService.addItem` | `@Transactional` | `cart_item` | `SELECT ... FOR UPDATE` on existing line; `UNIQUE (user_id, item_id)` fallback | No |
| Set/remove cart line | `CartService.updateItem` / `removeItem` | `@Transactional` | `cart_item` | Ownership predicate `AND user_id = :userId`; rows-affected = 1 | No |
| Clear store cart | `CartService.clearCart` | `@Transactional` | `cart_item` | Store-scoped `DELETE ... item_id IN (SELECT ...)` | No |
| Checkout preview | `OrderService.getCheckoutPreview` | `@Transactional(readOnly = true)` | — | — | No |
| **Lock order** | `OrderService.createOrder` | `@Transactional` | `orders`, `order_item`, `cart_item` (via `CartSettlementPort`) | `FOR UPDATE` cart rows + delete row-count equality check | No |
| **Pay order** | `OrderStateService.payOrder` | `@Transactional` | `orders` | Single conditional `UPDATE ... AND status = 'PENDING_PAYMENT'` | Yes — `OrderStatusChangedEvent(PAID)` |
| **Cancel unpaid order** | `OrderStateService.cancelOrder` | `@Transactional` | `orders` | Single conditional `UPDATE ... AND status = 'PENDING_PAYMENT'` | Yes — `OrderStatusChangedEvent(CANCELLED)` |
| Order history / detail | Member 3's `CustomerOrderService.listOrders` / `OrderService.getOrder` | `@Transactional(readOnly = true)` | — | Ownership check for single detail | No |

### 4.2 Per-Store Cart Transactions

**Store resolution and read model.** A cart line has no store column, so `CartRepository.findItem(itemId)` joins `menu_item` and `menu_category` to obtain the dish's `store_id` and `is_available`. `CartService.buildView(userId, storeId)` loads the store reference (`store_id`, `name`, `is_open`) and all rows of the customer's cart that belong to that store:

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

Line totals, `totalQuantity`, `subtotal`, and `hasUnavailableItems` are computed in Java from the current catalog price, so the cart always previews live prices and flags dishes that became unavailable (`is_available = 0`).

**Add-to-cart merge under a row lock.** `CartService.addItem` validates `quantity ∈ [1, 99]` (`400` otherwise), resolves the dish's store and rejects unavailable dishes (`409`). It then locks the existing cart line, if any:

```sql
SELECT quantity FROM cart_item
 WHERE user_id = :userId AND item_id = :itemId
   FOR UPDATE;
```

- If the row exists, the incoming quantity is merged in the service; `merged > 99` raises `409` and rolls back. The subsequent update is still ownership-scoped (`WHERE user_id = :userId AND item_id = :itemId`) and must affect exactly one row, otherwise `409`.
- If the row does not exist, a plain `INSERT` is attempted; the `UNIQUE (user_id, item_id)` constraint is the database-level guard against two concurrent first-time inserts.

**Ownership-scoped updates and deletes.** For `PATCH`/`DELETE /api/cart/items/{cartItemId}`, `findStoreIdForOwnedItem(cartItemId, userId)` first resolves the line's store (returning `404` if the line does not exist or belongs to another customer), performs the mutation with `AND user_id = :userId`, requires rows-affected = `1`, and returns the refreshed view for that store. `DELETE /api/cart?storeId=` removes every line of that customer whose dish belongs to the store:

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

All of these methods execute in a single local transaction; any thrown `CartException` (`400`/`404`/`409`) rolls back the statement(s) of that request.

### 4.3 Two-Step Lock: Checkout Preview and Order-Locking Transaction

**Step 1 — read-only checkout preview.** `GET /api/orders/checkout-preview?storeId=` (called when `/checkout` opens) is a single `@Transactional(readOnly = true)` snapshot: it reads the store (`404` if missing), loads the customer's store cart through `CartSettlementPort.loadStoreCart` (same join as above, without `FOR UPDATE`), computes `lineTotal`, `totalQuantity`, `totalAmount`, and `hasUnavailableItems`, then lists `customer_address` rows ordered by `is_default DESC, updated_at DESC, address_id`. The suggested default is the first row flagged `is_default`, falling back to the first address or `null`. This endpoint writes nothing; it only prepares the UI for confirmation.

**Step 2 — atomic order lock (`POST /api/orders`, `201 Created`).** `OrderService.createOrder` runs entirely inside one local `@Transactional` boundary:

```mermaid
sequenceDiagram
  autonumber
  participant U as Checkout page
  participant S as OrderService
  participant O as OrderRepository
  participant P as CartSettlementPort (CartRepository)
  participant DB as MySQL InnoDB
  U->>S: POST /api/orders {storeId, addressId, remark?}
  S->>S: validate ids; remark trim / blank→null / ≤255
  S->>O: findStore(storeId)
  O->>DB: SELECT ... FROM store WHERE store_id = ?
  S->>S: !is_open → 409
  S->>P: loadStoreCartForUpdate(customerId, storeId)
  P->>DB: SELECT cart lines JOIN menu_item/menu_category ... FOR UPDATE
  S->>S: empty → 409; any !is_available → 409
  S->>O: findAddress(customerId, addressId)
  O->>DB: SELECT ... FROM customer_address WHERE address_id=? AND user_id=?
  S->>S: total = Σ round(unit_price × quantity, 2), price read under lock
  S->>O: insertOrder(... PENDING_PAYMENT snapshot ...)
  O->>DB: INSERT INTO orders (...) — generated order_id
  S->>O: insertOrderItems(orderId, lines)
  O->>DB: INSERT INTO order_item (item_id, item_name, unit_price, quantity)
  S->>P: removeStoreCartItems(customerId, storeId)
  P->>DB: DELETE FROM cart_item WHERE user_id=? AND item_id IN (store dishes)
  S->>S: removed != locked line count → 409 (rollback)
  S-->>U: 201 OrderDetail (PENDING_PAYMENT)
```

1. **Request validation.** `customerId`, `storeId`, and `addressId` must be positive (`400`); `remark` is trimmed, an empty string becomes `null`, and a length above 255 characters raises `400`.
2. **Store existence and opening state.** `findStore(storeId)` reads `store_id, name, city, address, phone, opening_hours, is_open`. Missing store → `404`; `is_open = 0` → `409 Store is currently closed.`
3. **Locking read of the store cart.** `CartSettlementPort.loadStoreCartForUpdate(customerId, storeId)` delegates to `CartRepository.findStoreCartRows(userId, storeId, true)`, which appends `FOR UPDATE` to the store-cart join:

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

   An empty result raises `409 Cart is empty for this store.` Any line with `is_available = 0` raises `409 Some items are no longer available.` Because this is a locking read, concurrent lock attempts by the same customer on the same store are serialized on those cart rows, and the prices/availability used for the snapshot are the latest committed values observed under lock.
4. **Address ownership and delivery snapshot.** `findAddress(customerId, addressId)` filters by both `address_id` and `user_id`, so another customer's address id yields `404 Address not found.` (no cross-customer leak). The snapshot is built as `contact_name = recipient_name`, `contact_phone = recipient_phone`, and `delivery_address = address_line + ", " + city`.
5. **Total computation.** For each locked line, `lineTotal = unitPrice × quantity` rounded `HALF_UP` to 2 decimals; the sum is the `total_amount` snapshot. Prices are **current menu prices** (`mi.price`), not client-supplied values.
6. **Header insert.** One `INSERT INTO orders` writes `user_id, store_id, address_id, status = 'PENDING_PAYMENT', contact_name, contact_phone, delivery_address, remark, total_amount, payment_method = NULL, paid_at = NULL, created_at = NOW(), updated_at = NOW()` and retrieves the generated `order_id` through `GeneratedKeyHolder`.
7. **Item snapshot insert.** For every locked cart line, one `INSERT INTO order_item (order_id, item_id, item_name, unit_price, quantity)` stores the dish id (nullable FK), name, unit price, and quantity. There is no `line_total` column by design.
8. **Store cart clearance with a row-count guard.** `CartSettlementPort.removeStoreCartItems(customerId, storeId)` deletes the store-scoped cart rows. If `removed != lines.size()`, the service raises `409 Cart changed during checkout. Please review your cart and try again.` and the whole transaction rolls back.
9. **Result.** The committed order is re-read via `findDetail(orderId)` (header joined with `store.name`, items ordered by `order_item_id`) and returned with `201`.

**Why the lock is correct under concurrency.**

- *Two concurrent checkout submissions for the same customer and store:* both execute the `FOR UPDATE` join. The first acquires the row locks; the second blocks. After the first commits (rows deleted), the second's locking read observes no rows and raises `409 Cart is empty for this store.` — no duplicate order can be created. Under InnoDB's default `REPEATABLE READ`, a locking read reads the latest committed version rather than a stale snapshot.
- *An add-to-cart arrives while checkout is between the locking read and the delete:* adding the same dish waits on the locked row; a brand-new dish row can be inserted concurrently, but then the final `DELETE` removes `lines.size() + 1` rows, the mismatch triggers `409`, and the rollback also restores the rows deleted by that transaction. The cart remains exactly as the customer left it apart from the rejected/added operation outcome.
- *A dish is taken offline or repriced concurrently:* the locking read sees the committed state after any in-flight update commits; an unavailable dish aborts the lock with `409`, and a price change is reflected in the snapshot price.
- *Failure at any step:* because the `orders` insert, `order_item` inserts, and `cart_item` delete share one transaction, any exception rolls all three back. There is never a committed order whose cart was not cleared, nor a cleared cart without an order.
- *No event at lock time:* the order is still unpaid (`PENDING_PAYMENT`); merchants are not notified until payment succeeds. The lock transaction publishes no domain event.

### 4.4 Cashier Payment and Unpaid Cancellation Transactions

Both state transitions live in `OrderStateService` (`modules.order` root) and follow the same pattern: validate ids, normalize input, verify ownership, execute a single conditional `UPDATE`, inspect rows affected, publish an event inside the still-open transaction, and return the refreshed `OrderDetail`.

**Payment method normalization (API layer).** `POST /api/orders/{orderId}/pay` requires a non-blank `paymentMethod`; the service trims and upper-cases it and accepts only `CARD`, `WALLET`, `CASH` (`400 Unsupported payment method.` otherwise). The database column remains a non-blank `VARCHAR(32)`, so the schema stays flexible while the public API has a closed domain.

**Ownership pre-check.** `findOwnership(orderId)` reads `user_id, store_id, status` from `orders`. Missing order → `404 Order not found.`; order owned by another customer → `403 Order access denied.`; otherwise the stored `store_id` is reused for the event payload without another query.

**Pay transaction (`PENDING_PAYMENT → PAID`).**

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

Rows affected must equal `1`; otherwise `409 Order is not awaiting payment.` is raised and the transaction rolls back. Writing `status`, `payment_method`, and `paid_at` in the same statement guarantees that a `PAID` order can never carry a null payment method or null `paid_at`.

**Cancel transaction (`PENDING_PAYMENT → CANCELLED`).**

```sql
UPDATE orders
   SET status = 'CANCELLED',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND user_id = :userId
   AND status = 'PENDING_PAYMENT';
```

Rows affected must equal `1`; otherwise `409 Only unpaid orders can be cancelled.` Once an order is `PAID`, the predicate can never match again, which enforces the "no post-payment cancellation" rule at the SQL level without an extra `SELECT`.

**Concurrency and idempotency semantics.** There is no explicit `SELECT ... FOR UPDATE` in the payment or cancellation path: the single conditional `UPDATE` is the serialization point, and InnoDB takes an exclusive row lock while evaluating the predicate. If a payment and a cancellation (or two payments, or a double-click) race for the same order, exactly one statement matches `status = 'PENDING_PAYMENT'` and commits; every other one affects 0 rows, receives `409`, and publishes no event. Callers react by refetching the order snapshot rather than retrying blindly.

**Post-commit event decoupling.** Immediately after the conditional update succeeds — still inside the transaction — the service publishes:

```java
new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.PAID.name(), Instant.now())
// or
new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.CANCELLED.name(), Instant.now())
```

The order module (including `OrderStateService`) has zero compile-time dependency on `SseHub`. In `modules.delivery.internal`, Member 3's `SseNotificationListener` declares:

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
public void onOrderStatusChanged(OrderStatusChangedEvent event)
```

Consequences:

- If the transaction rolls back, the listener never runs — no phantom "paid" signal reaches any client.
- On commit, the listener broadcasts `order-status` with `{orderId, storeId, status, occurredAt}` to the customer's order channel for both `PAID` and `CANCELLED`, and additionally to the merchant store channel for `PAID` (merchant status set: `PAID`, `PREPARING`, `READY`, `DELIVERING`, `DELIVERED`), so the merchant order board refreshes immediately after payment while `CANCELLED` stays customer-only.
- The customer's cashier/orders UI updates from its own `200` response; SSE keeps the other tabs and Member 3's tracking views consistent.

### 4.5 Read-Path Query Design

- **Checkout preview**: one store lookup, one cart join, one address list query — three reads, no writes, wrapped in a read-only transaction.
- **Order history (`GET /api/orders`)**: Member 3's `CustomerOrderService`/`CustomerOrderRepository` summary query is preserved unchanged; Member 2's duplicate list query (`OrderService.listOrders` / `OrderRepository.listByUser`) was removed. `OrderController` delegates the list operation to `CustomerOrderService.listOrders(customerId)` and returns `CustomerOrderSummaryView[]` ordered by `created_at DESC, order_id DESC`, using `idx_orders_user_created`.
- **Single order (`GET /api/orders/{orderId}`)**: ownership is checked first (`404` vs `403`), then the header and its items are assembled with one item query (`ORDER BY order_item_id`). `getOrder` shares the `OrderDetail` response shape with lock/payment so the cashier and checkout flow use one model; Member 3's history cards keep their lighter `CustomerOrderSummary` model.
- **Store search (`GET /api/stores`)**: city is an exact filter; `keyword` is trimmed, limited to 80 characters, lower-cased, and escaped for `%`/`_` before `LIKE`. Keyword matching uses `LOWER(...) LIKE :pattern` on `store.name`, `cuisine_type`, `description`, or an `EXISTS` semi-join over available dishes (`menu_item` joined to `menu_category` for the store), which avoids duplicate store rows that a `LEFT JOIN` would produce. `available_dish_count` is a correlated `COUNT(*)` subquery; results are ordered open-first (`is_open DESC, store_id`). A second batched query over the matched store IDs collects up to three distinct matching dish names per store for display. `cities` comes from `SELECT DISTINCT city FROM store ORDER BY city`.
- **Store menu (`GET /api/stores/{storeId}/menu`)**: the store profile is read with `404` on miss; categories are read ordered by `sort_order, category_id` and dishes by `category_id, item_id`, then grouped in memory into the two-level `parentId` structure — two queries in total regardless of menu size.

---

## 5. Error Handling and Frontend Consistency Contract

| Failure | HTTP / code | Backend behavior | Frontend behavior |
|---|---|---|---|
| Missing/invalid ids, malformed JSON, quantity outside 1–99, remark > 255, unsupported payment method | `400 / 40000` | `CartException.badRequest` / `OrderException.badRequest` / controller `@ExceptionHandler` for unreadable or missing parameters | Field-level message localized via `errorText(...)`; user corrects input |
| No session | `401 / 40100` | `AuthService.requireCurrentUser` | Protected ordering pages gate via shared `useCurrentUserQuery` and redirect to `/login?redirect=...`; mutation error shows "session expired" |
| Non-customer role or another customer's order | `403 / 40300` | `requireCustomerId` / `OrderException.forbidden` | Customer-only notice with "switch account"; order detail shows access error |
| Missing store, dish, cart line, address, or order | `404 / 40400` | `notFound(...)` | Dedicated "not found" state with navigation back to stores/orders |
| Closed store, empty cart, unavailable dish, merged quantity > 99, cart changed during checkout, payment/cancel conflict | `409 / 40900` | `conflict(...)` → transaction rollback | `commands.ts` refetches the related query (`cart`, `checkoutPreview`, `orderDetail`, shared `['customer-orders']`) **before** rejecting, then the page shows a localized "information was refreshed" message and the updated state |

The frontend enforces the same invariant as the backend: a `409` is never displayed against stale data. For example, if a second tab empties the cart before the customer submits `/checkout`, the `POST /api/orders` conflict triggers a refetch of `checkout-preview`; the view transitions to the "Nothing to check out" state. Likewise, a `409` on `/pay/:orderId` refetches the order detail so the cashier switches to the actual `PAID` / `CANCELLED` panel.

---

## 6. Verification and Test Evidence

### 6.1 Backend

`./mvnw verify` (Java 21, Spring Boot 3.5) completed with `BUILD SUCCESS`: **177 tests run, 0 failures, 0 errors, 18 skipped**, Spotless check passed, and Checkstyle reported **0 violations**. The ArchUnit suite `architecture.ModuleArchitectureTest` ran 11 architecture rules with 0 failures, confirming `internal` encapsulation, acyclic module dependencies, and table write ownership.

| Test class | Tests | Focus |
|---|---|---|
| `modules.cart.internal.CartServiceTest` | 14 | Store-scoped read model, quantity validation, merge under lock, cap 99 conflict, ownership checks, clear |
| `modules.cart.internal.CartControllerTest` | 7 | HTTP status/envelope mapping, auth/role guard, invalid request handling |
| `modules.order.OrderStateServiceTest` | 8 | Pay/cancel conditional updates, ownership `403`/`404`, conflict on non-pending state, event payload publication |
| `modules.order.internal.OrderServiceTest` | 13 | Lock transaction order and snapshots, empty/unavailable/closed conflicts, address ownership, row-count mismatch rollback, preview |
| `modules.order.internal.OrderControllerTest` | 8 | Lock `201`, preview, Member 3 order summary list delegation, detail, pay/cancel envelope mapping |
| `modules.order.internal.StorefrontServiceTest` | 7 | Keyword normalization/escaping, matched dish limit, menu grouping, validation |
| `modules.order.internal.StorefrontControllerTest` | 3 | public read-only storefront endpoints |
| `persistence.OrderingFlowIntegrationTest` | 4 (skipped here) | MySQL-backed: per-store cart isolation & quantity rules; lock snapshots/price/clear cart/pay; cancel & cross-customer access; storefront search & menu |

`OrderingFlowIntegrationTest` is guarded by `@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")`. It is skipped in this sandbox because MySQL 8.4 / Docker is unavailable; the CI `integration-test` job runs it against a real MySQL container (`make backend-it`). It compiled successfully as part of `verify`.

### 6.2 Frontend

`npm run verify` completed successfully: `oxfmt --check`, `oxlint` (0 warnings / 0 errors, including all feature/pages import-boundary rules), `vue-tsc --noEmit` + node tsconfig, Vitest, and `vite build`.

| Test file | Tests | Focus |
|---|---|---|
| `src/features/ordering/ordering.test.ts` | 5 | Store search render & filter/navigation emits; search error state; checkout submit posts `{storeId, addressId, remark}` and emits `pay`; `409` on create refetches preview before reporting; cashier pays with the selected method and shows the paid state |
| `src/features/customer-orders/components/CustomerOrdersList.test.ts` | 4 | Member 3 history rendering/empty/401 preserved; pending orders expose Pay now / Cancel order actions emitting to the page |
| `src/app/App.test.ts` | 4 | Member 3 shell + workspace home EN→中文 switch, `/health`, unknown-path redirect, signed-in customer opening `/orders` |

Whole suite: **15 test files, 90 tests passed**. Production build completed successfully with `dist/` emitted.

### 6.3 Contract and Generated Client

- `scripts/bundle-openapi.sh --check` — bundled `api/openapi/openapi.yaml` is in sync with fragments.
- `redocly lint api/openapi/openapi.yaml` — valid, zero errors.
- Orval generation completed; `frontend/src/shared/api/generated/` preserves Member 3's `customer-orders` endpoint and adds the `storefront`, `cart`, and ordering `orders` endpoints plus models (`Cart`, `CartItem`, `CheckoutPreview`, `OrderDetail`, `OrderLine`, `StoreMenu`, `StoreSearchResult`, etc.) consumed through `features/ordering/api.ts` and Member 3's `features/customer-orders/api.ts`.

---

## 7. Traceability to the Member 2 Deliverable

| Course requirement for Member 2 | Where it is satisfied |
|---|---|
| Two-step order lock: address / item / price snapshots | `modules.order.internal.OrderService.createOrder` + `CartSettlementPort`; `orders` snapshot columns, `order_item.item_name/unit_price`; integration scenario `lockOrderSnapshotsPricesClearsCartAndPaySucceeds` |
| Cashier payment transactions | `modules.order.OrderStateService.payOrder` / `cancelOrder`; conditional `UPDATE ... AND status = 'PENDING_PAYMENT'`; `OrderStatusChangedEvent` + after-commit listener |
| Four ordering-owned routes, home entry, history actions & store-scoped cart drawer | `frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage}.vue`, `features/ordering/*`; integration additions in Member 3's `pages/home/HomePage.vue` & `pages/orders/CustomerOrdersPage.vue` |
| Store ordering & cashier architecture and transaction design report | This section (English) and its Chinese mirror |
| Localized UI and contract hygiene | `features/ordering/labels.ts` (EN default / 中文), Zod-validated URL query filters, unified envelope, OpenAPI fragments + Orval client |

**Key implementation files**

| Area | Files |
|---|---|
| Cart module | `backend/src/main/java/com/quickbite/modules/cart/{CartLine,CartSettlementPort}.java`; `cart/internal/{CartController,CartService,CartRepository,CartException,CartView,CartItemView,CartItemAddRequest,CartItemUpdateRequest}.java` |
| Order module | `order/{OrderDetail,OrderLine,OrderStateService}.java`; `order/internal/{OrderController,OrderService,OrderRepository,OrderException,CreateOrderRequest,PayOrderRequest,CheckoutItemView,CheckoutPreviewView,AddressOptionView,StorefrontController,StorefrontService,StorefrontRepository,StorefrontException,StoreProfileView,StoreSummaryView,StoreSearchView,MenuItemView,MenuCategoryView,StoreMenuView}.java`; Member 3's `{CustomerOrderRepository,CustomerOrderService,CustomerOrderSummaryView}.java` preserved |
| Backend tests | `modules/cart/internal/{CartServiceTest,CartControllerTest}.java`; `modules/order/OrderStateServiceTest.java`; `modules/order/internal/{OrderServiceTest,OrderControllerTest,StorefrontServiceTest,StorefrontControllerTest}.java`; `persistence/OrderingFlowIntegrationTest.java` |
| API contract | `api/openapi/spec/{cart.yaml,order.yaml,document.yaml}`; bundled `api/openapi/openapi.yaml`; generated `frontend/src/shared/api/generated/**` |
| Frontend | `frontend/src/features/ordering/*`; `frontend/src/pages/ordering/{StoreSearchPage,StoreMenuPage,CheckoutPage,CashierPage,navigation.ts}`; integration hooks in `pages/home/HomePage.vue`, `pages/orders/CustomerOrdersPage.vue`, `features/customer-orders/{labels.ts,components/CustomerOrdersList.vue}`; `frontend/src/app/router.ts`; Member 3's `frontend/src/app/App.test.ts` preserved |
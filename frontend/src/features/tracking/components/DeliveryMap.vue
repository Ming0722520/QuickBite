<script setup lang="ts">
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { orderStatusLabel } from '@/shared/domain/orderStatus'
import { formatDateTime } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { MapPin, Navigation, Package, Store } from '@lucide/vue'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import {
  createBoundingBox,
  geocodeAddress,
  interpolatePoint,
  openStreetMapEmbedUrl,
  pointPositionInBox,
  type GeoPoint,
} from '../geocoding'
import { trackingLabels } from '../labels'

const props = defineProps<{ snapshot: TrackingSnapshot }>()

const labels = computed(() => trackingLabels[locale.value])
const storePoint = ref<GeoPoint | null>(null)
const deliveryPoint = ref<GeoPoint | null>(null)
const locating = ref(false)
const geocodingFailed = ref(false)
const now = ref(Date.now())

let geocodeController: AbortController | null = null
let clock: ReturnType<typeof setInterval> | null = null

const box = computed(() => {
  const points = [storePoint.value, deliveryPoint.value].filter(
    (point): point is GeoPoint => point !== null,
  )
  return createBoundingBox(points)
})

const embedUrl = computed(() => (box.value ? openStreetMapEmbedUrl(box.value) : null))

const storePosition = computed(() =>
  storePoint.value && box.value ? pointPositionInBox(storePoint.value, box.value) : null,
)
const deliveryPosition = computed(() =>
  deliveryPoint.value && box.value ? pointPositionInBox(deliveryPoint.value, box.value) : null,
)

const courierPoint = computed<GeoPoint | null>(() => {
  const store = storePoint.value
  const delivery = deliveryPoint.value
  if (!store || !delivery) return null

  if (props.snapshot.status === 'DELIVERED') return delivery
  if (props.snapshot.status !== 'DELIVERING') return store

  const pickedUpAt = props.snapshot.pickedUpAt
    ? new Date(props.snapshot.pickedUpAt).getTime()
    : Number.NaN
  if (Number.isNaN(pickedUpAt)) return store

  const elapsedMinutes = Math.max(0, (now.value - pickedUpAt) / 60_000)
  const progress = Math.min(0.94, elapsedMinutes / 30)
  return interpolatePoint(store, delivery, progress)
})

const courierPosition = computed(() =>
  courierPoint.value && box.value ? pointPositionInBox(courierPoint.value, box.value) : null,
)

async function locateAddresses(): Promise<void> {
  geocodeController?.abort()
  geocodeController = new AbortController()
  const signal = geocodeController.signal

  storePoint.value = null
  deliveryPoint.value = null
  geocodingFailed.value = false
  locating.value = true

  const storeQuery = [
    props.snapshot.storeName,
    props.snapshot.storeAddress,
    props.snapshot.storeCity,
  ]
    .filter(Boolean)
    .join(', ')
  const deliveryQuery = [props.snapshot.deliveryAddress, props.snapshot.storeCity]
    .filter(Boolean)
    .join(', ')

  const store = await geocodeAddress(storeQuery, signal)
  if (signal.aborted) return
  const delivery = await geocodeAddress(deliveryQuery, signal)
  if (signal.aborted) return

  storePoint.value = store
  deliveryPoint.value = delivery
  locating.value = false
  geocodingFailed.value = !store || !delivery
}

watch(
  () => [
    props.snapshot.storeName,
    props.snapshot.storeAddress,
    props.snapshot.storeCity,
    props.snapshot.deliveryAddress,
  ],
  () => {
    void locateAddresses()
  },
  { immediate: true },
)

clock = setInterval(() => {
  now.value = Date.now()
}, 30_000)

onBeforeUnmount(() => {
  geocodeController?.abort()
  if (clock) clearInterval(clock)
})
</script>

<template>
  <section class="qb-map-card qb-card" :aria-label="labels.mapTitle">
    <header class="qb-map-card__header">
      <div>
        <p class="qb-eyebrow">{{ labels.mapTitle }}</p>
        <h2>{{ snapshot.storeName }}</h2>
      </div>
      <QbBadge tone="info">
        <Navigation :size="13" aria-hidden="true" />
        {{ orderStatusLabel(snapshot.status, locale) }}
      </QbBadge>
    </header>

    <div class="qb-map">
      <iframe
        v-if="embedUrl"
        class="qb-map__frame"
        :src="embedUrl"
        :title="labels.mapTitle"
        loading="lazy"
        referrerpolicy="no-referrer"
      />

      <div v-if="locating" class="qb-map__fallback" role="status" aria-live="polite">
        <MapPin :size="22" aria-hidden="true" />
        <span>{{ labels.mapLoading }}</span>
      </div>

      <div v-else-if="!embedUrl" class="qb-map__fallback">
        <MapPin :size="22" aria-hidden="true" />
        <span>{{ labels.mapFallback }}</span>
      </div>

      <template v-if="embedUrl && storePosition">
        <span
          class="qb-map-marker qb-map-marker--store"
          :style="{ left: `${storePosition.left}%`, top: `${storePosition.top}%` }"
          :aria-label="labels.storeLocation"
        >
          <Store :size="15" aria-hidden="true" />
        </span>
        <span
          v-if="deliveryPosition"
          class="qb-map-marker qb-map-marker--destination"
          :style="{ left: `${deliveryPosition.left}%`, top: `${deliveryPosition.top}%` }"
          :aria-label="labels.deliveryLocation"
        >
          <MapPin :size="15" aria-hidden="true" />
        </span>
        <span
          v-if="courierPosition && snapshot.assignedAt"
          class="qb-map-marker qb-map-marker--courier"
          :style="{ left: `${courierPosition.left}%`, top: `${courierPosition.top}%` }"
          :aria-label="labels.courierRoutePosition"
        >
          <Package :size="14" aria-hidden="true" />
        </span>
      </template>
    </div>

    <p v-if="geocodingFailed && embedUrl" class="qb-note">{{ labels.mapFallback }}</p>
    <p v-if="snapshot.status === 'DELIVERING' && courierPosition" class="qb-note">
      {{ labels.mapApproximate }}
    </p>

    <dl class="qb-map-route">
      <div>
        <dt>{{ labels.storeLocation }}</dt>
        <dd>
          <strong>{{ snapshot.storeName }}</strong>
          <span>{{ snapshot.storeAddress }}, {{ snapshot.storeCity }}</span>
        </dd>
      </div>
      <div>
        <dt>{{ labels.deliveryLocation }}</dt>
        <dd>
          <strong>{{ snapshot.deliveryAddress }}</strong>
        </dd>
      </div>
    </dl>

    <dl class="qb-map-timestamps">
      <div>
        <dt>{{ labels.assignedAt }}</dt>
        <dd>{{ formatDateTime(snapshot.assignedAt, locale) }}</dd>
      </div>
      <div>
        <dt>{{ labels.pickedUpAt }}</dt>
        <dd>{{ formatDateTime(snapshot.pickedUpAt, locale) }}</dd>
      </div>
      <div>
        <dt>{{ labels.deliveredAt }}</dt>
        <dd>{{ formatDateTime(snapshot.deliveredAt, locale) }}</dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.qb-map-card {
  display: grid;
  gap: 1rem;
}

.qb-map-card__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}

.qb-map-card__header h2 {
  margin: 0.2rem 0 0;
  font-size: 1.05rem;
}

.qb-map {
  position: relative;
  min-height: 18rem;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #e8eee9;
}

.qb-map__frame {
  display: block;
  width: 100%;
  height: 100%;
  min-height: 18rem;
  border: 0;
  filter: saturate(0.82) contrast(0.96);
}

.qb-map__fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.65rem;
  min-height: 18rem;
  padding: 1.5rem;
  color: #52675c;
  font-size: 0.85rem;
  line-height: 1.6;
  text-align: center;
}

.qb-map-marker {
  position: absolute;
  z-index: 2;
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border: 2px solid #ffffff;
  border-radius: 50%;
  color: #ffffff;
  transform: translate(-50%, -50%);
  box-shadow: 0 2px 10px rgb(20 33 28 / 28%);
  transition:
    left 0.6s ease,
    top 0.6s ease;
}

.qb-map-marker--store {
  background: #1f7a5c;
}

.qb-map-marker--destination {
  background: #b94b3c;
}

.qb-map-marker--courier {
  z-index: 3;
  background: #245a7a;
  animation: qb-courier-pulse 1.8s ease-in-out infinite;
}

.qb-map-route,
.qb-map-timestamps {
  display: grid;
  gap: 0.75rem;
  margin: 0;
}

.qb-map-route {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.qb-map-timestamps {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding-top: 0.85rem;
  border-top: 1px solid var(--ui-border);
}

.qb-map-route dt,
.qb-map-timestamps dt {
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.qb-map-route dd,
.qb-map-timestamps dd {
  display: grid;
  gap: 0.18rem;
  margin: 0.25rem 0 0;
  font-size: 0.82rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-map-route dd span {
  color: #52675c;
}

@keyframes qb-courier-pulse {
  50% {
    box-shadow: 0 0 0 0.45rem rgb(36 90 122 / 18%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .qb-map-marker,
  .qb-map-marker--courier {
    transition: none;
    animation: none;
  }
}

@media (max-width: 639px) {
  .qb-map-card__header {
    flex-direction: column;
  }

  .qb-map-route,
  .qb-map-timestamps {
    grid-template-columns: 1fr;
  }
}
</style>

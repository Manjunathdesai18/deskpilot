import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate } from 'k6/metrics';

// Drives the public inbound-email webhook. The seeded demo tenant secret is
// `demo-inbound-secret`; override with -e INBOUND_SECRET=... for another tenant.
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const TENANT_SLUG = __ENV.TENANT_SLUG || 'demo';
const INBOUND_SECRET = __ENV.INBOUND_SECRET || 'demo-inbound-secret';

const duplicates = new Counter('inbound_duplicates');
const accepted = new Rate('inbound_accepted');

export const options = {
  scenarios: {
    ingest: {
      executor: 'ramping-arrival-rate',
      startRate: 5,
      timeUnit: '1s',
      preAllocatedVUs: 20,
      maxVUs: 100,
      stages: [
        { target: 20, duration: '30s' },
        { target: 50, duration: '60s' },
        { target: 50, duration: '60s' },
        { target: 0, duration: '15s' },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<750', 'p(99)<1500'],
    inbound_accepted: ['rate>0.99'],
  },
};

export function setup() {
  const health = http.get(`${BASE_URL}/actuator/health`);
  check(health, { 'API is healthy': (r) => r.status === 200 });
}

export default function () {
  // One in five submissions replays the previous Message-ID, exercising
  // idempotent ingestion instead of only the happy path.
  const previous = __VU in (globalThis.__lastMessageId || {}) ? globalThis.__lastMessageId[__VU] : null;
  const replay = previous && __ITER % 5 === 0;
  const messageId = replay ? previous : `k6-${__VU}-${__ITER}-${Date.now()}`;
  if (!globalThis.__lastMessageId) globalThis.__lastMessageId = {};
  globalThis.__lastMessageId[__VU] = messageId;

  const payload = JSON.stringify({
    tenantSlug: TENANT_SLUG,
    from: `loadtest+${__VU}@example.com`,
    fromName: `Load Test ${__VU}`,
    subject: replay ? 'Replayed delivery' : `Checkout failing for order ${__ITER}`,
    body: replay
      ? 'The same inbound email delivered twice by the provider.'
      : 'Customer reports that checkout returns a 500 after entering card details. Browser: Chrome 131.',
    messageId,
  });

  const response = http.post(`${BASE_URL}/api/v1/inbound/email`, payload, {
    headers: {
      'Content-Type': 'application/json',
      'X-Inbound-Secret': INBOUND_SECRET,
    },
    tags: { name: 'POST /api/v1/inbound/email' },
  });

  const ok = check(response, {
    'webhook accepted': (r) => r.status === 200,
    'ticket returned': (r) => {
      try {
        return Boolean(r.json('ticketId'));
      } catch (_) {
        return false;
      }
    },
  });
  accepted.add(ok);
  if (ok && response.json('duplicate') === true) duplicates.add(1);
}

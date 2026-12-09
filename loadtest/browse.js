import http from 'k6/http';
import { check, group, sleep } from 'k6';

// Exercises the authenticated inbox paths: list, filter, and detail. Run against
// a seeded workspace so the list contains realistic rows. Override credentials
// with -e EMAIL=... -e PASSWORD=... -e TENANT_SLUG=...
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const EMAIL = __ENV.EMAIL || 'admin@deskpilot.dev';
const PASSWORD = __ENV.PASSWORD || 'Demo123!';
const TENANT_SLUG = __ENV.TENANT_SLUG || 'demo';

export const options = {
  scenarios: {
    browse: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 20),
      duration: __ENV.DURATION || '2m',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:list}': ['p(95)<400', 'p(99)<900'],
    'http_req_duration{name:detail}': ['p(95)<250', 'p(99)<600'],
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const login = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: EMAIL, password: PASSWORD, tenantSlug: TENANT_SLUG }),
    { headers: { 'Content-Type': 'application/json' }, tags: { name: 'login' } },
  );
  check(login, { 'login succeeded': (r) => r.status === 200 });
  return { token: login.json('accessToken') };
}

export default function (data) {
  const headers = { Authorization: `Bearer ${data.token}` };

  group('inbox list', () => {
    const response = http.get(`${BASE_URL}/api/v1/tickets?limit=25`, {
      headers,
      tags: { name: 'list' },
    });
    check(response, { 'list is 200': (r) => r.status === 200 });

    const first = response.json('items.0.id');
    if (first) {
      group('ticket detail', () => {
        const detail = http.get(`${BASE_URL}/api/v1/tickets/${first}`, {
          headers,
          tags: { name: 'detail' },
        });
        check(detail, {
          'detail is 200': (r) => r.status === 200,
          'detail has comments': (r) => Array.isArray(r.json('comments')),
        });
      });
    }
  });

  group('analytics', () => {
    const summary = http.get(`${BASE_URL}/api/v1/analytics/summary?days=14`, {
      headers,
      tags: { name: 'analytics' },
    });
    check(summary, { 'analytics is 200': (r) => r.status === 200 });
  });

  sleep(Math.random() * 1.5 + 0.5);
}

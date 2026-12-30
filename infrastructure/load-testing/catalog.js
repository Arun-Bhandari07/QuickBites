import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 3, duration: '60s',
  thresholds: { http_req_failed: ['rate<0.01'], http_req_duration: ['p(95)<500'] },
};

export default function () {
  const response = http.get(`${__ENV.BASE_URL || 'http://localhost:8080'}/api/v1/catalog/food-items?size=20`);
  check(response, { 'returns a catalog page': r => r.status === 200 && Array.isArray(r.json('content')) });
  sleep(1);
}

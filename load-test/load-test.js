import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '15s', target: 100 },
    { duration: '15s', target: 200 },
    { duration: '15s', target: 300 },
    { duration: '15s', target: 400 },
    { duration: '15s', target: 500 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'],
  },
};

const URL = 'https://shimpyogil-api.duckdns.org/api/v1/routes/search';
const PAYLOAD = JSON.stringify({
  mode: 'WALK',
  startLat: 37.481426,
  startLng: 126.997596,
  destLat: 37.476530,
  destLng: 126.981685,
});

const PARAMS = {
  headers: { 'Content-Type': 'application/json' },
  timeout: '10s',
};

export default function () {
  const res = http.post(URL, PAYLOAD, PARAMS);
  check(res, {
    'status is 200': (r) => r.status === 200,
  });
  sleep(1);
}

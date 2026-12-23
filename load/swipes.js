// Load test: 50 customers swiping their cards for one minute.
// Start both services, then run: k6 run load/swipes.js
import http from 'k6/http';
import { check, sleep } from 'k6';

const CARD_VAULT = __ENV.CARDVAULT_URL || 'http://localhost:8080';
const SPEND_WISE = __ENV.SPENDWISE_URL || 'http://localhost:8081';
const JSON_HEADERS = { headers: { 'Content-Type': 'application/json' } };
const CUSTOMERS = 50;

export const options = {
  scenarios: {
    swipes: {
      executor: 'ramping-vus',
      stages: [
        { duration: '10s', target: CUSTOMERS },
        { duration: '40s', target: CUSTOMERS },
        { duration: '10s', target: 0 },
      ],
    },
  },
  // The run fails if the system is too slow or gives errors
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:swipe}': ['p(95)<500'],
    checks: ['rate>0.99'],
  },
};

// Runs once before the test: gives every virtual customer a card of their own
export function setup() {
  const cards = [];
  const run = String(Date.now()).slice(-8);
  for (let i = 0; i < CUSTOMERS; i++) {
    const customer = http.post(`${CARD_VAULT}/api/customers`, JSON.stringify({
      fullName: `Load Tester ${i}`,
      panNumber: pan(Number(run) * 100 + i),
      aadhaarNumber: `${run}${String(i).padStart(4, '0')}`,
      monthlyIncome: 9000000,
      creditScore: 800,
      phone: '9876543210',
    }), JSON_HEADERS);
    const card = http.post(`${CARD_VAULT}/api/cards/issue`, JSON.stringify({
      customerId: customer.json('id'), cardType: 'ELITE',
    }), JSON_HEADERS);
    cards.push(card.json('cardNumber'));
  }
  return cards;
}

export default function (cards) {
  const response = http.post(`${SPEND_WISE}/api/transactions`, JSON.stringify({
    cardNumber: cards[(__VU - 1) % cards.length], merchantName: 'Zomato', amount: 100,
  }), { ...JSON_HEADERS, tags: { name: 'swipe' } });
  check(response, { 'swipe approved': (r) => r.status === 200 && r.json('status') === 'SUCCESS' });
  sleep(0.1);
}

// A valid-looking PAN (AAAAA9999A) that is different for every number
function pan(number) {
  const letter = () => { const l = String.fromCharCode(65 + (number % 26)); number = Math.floor(number / 26); return l; };
  const letters = letter() + letter() + letter() + letter() + letter();
  const last = letter();
  return letters + String(1000 + (number % 9000)) + last;
}

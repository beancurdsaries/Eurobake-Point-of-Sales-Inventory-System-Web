#!/usr/bin/env node
// End-to-end smoke test through the nginx edge of a running stack (docker compose up).
//   node scripts/smoke-test.mjs [base-url]
// Uses the demo accounts, so the services need the demo profile. It makes real sales and one
// refund in that database.
const base = process.argv[2] ?? 'http://localhost:8080';
const out = [];
const check = (name, ok, detail = '') => out.push(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? '  ' + detail : ''}`);
async function call(method, path, token, body) {
  const res = await fetch(base + path, {
    method, headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json; try { json = JSON.parse(text); } catch { json = text; }
  return { status: res.status, json, headers: res.headers };
}
const users = {
  cashier: { username: 'demo_cashier', password: 'Ensaymada!26' },
  admin: { username: 'demo_admin', password: 'Pandesal!26' },
};
const cashier = (await call('POST', '/api/auth/login', null, users.cashier)).json.token;
const admin = (await call('POST', '/api/auth/login', null, users.admin)).json.token;
check('cashier and admin sign in', !!cashier && !!admin);

const bad = await call('POST', '/api/auth/login', null, { username: users.cashier.username, password: 'wrong-password' });
check('wrong password is 401 with a problem body', bad.status === 401 && bad.json.code === 'INVALID_CREDENTIALS', `traceId=${bad.json.traceId ? 'yes' : 'no'}`);
await call('POST', '/api/auth/login', null, users.cashier); // resets the failure count

const stock = (await call('GET', '/api/inventory/batches/sellable?limit=100', cashier)).json;
const pick = (name) => stock.filter((b) => b.productName === name).sort((a, b) => a.expiresOn.localeCompare(b.expiresOn))[0];
const pandesal = pick('Pandesal'), loaf = pick('Banana Loaf');
check('FEFO stock list has Pandesal and Banana Loaf', !!pandesal && !!loaf, `${stock.length} batches`);

const sale = { requestId: crypto.randomUUID(), lines: [{ batchId: pandesal.id, quantity: 3 }, { batchId: loaf.id, quantity: 2 }],
  expectedTotal: 305, payment: { method: 'CASH', cashTendered: 500 } };
const paid = await call('POST', '/api/sales/checkout', cashier, sale);
check('cash sale totals 305.00 with 195.00 change', paid.status === 201 && paid.json.total === 305 && paid.json.payment.change === 195,
  `status=${paid.status} total=${paid.json.total} change=${paid.json.payment?.change}`);
const replay = await call('POST', '/api/sales/checkout', cashier, sale);
check('replayed checkout returns the same order', replay.status === 200 && replay.json.id === paid.json.id && replay.headers.get('idempotent-replayed') === 'true');

const after = (await call('GET', '/api/inventory/batches/sellable?limit=100', cashier)).json.find((b) => b.id === pandesal.id);
check('stock deducted exactly once', after.quantity === pandesal.quantity - 3, `${pandesal.quantity} -> ${after.quantity}`);

const year = new Date().getFullYear() + 2;
const card = (number) => ({ requestId: crypto.randomUUID(), lines: [{ batchId: pandesal.id, quantity: 1 }], expectedTotal: 5,
  payment: { method: 'CARD', card: { number, expMonth: 12, expYear: year, cvc: '123', holderName: 'Test' } } });
const visa = await call('POST', '/api/sales/checkout', cashier, card('4242424242424242'));
check('approved card stores brand and last four only', visa.status === 201 && visa.json.payment.cardLast4 === '4242' && !JSON.stringify(visa.json).includes('4242424242424242'),
  `${visa.json.payment?.cardBrand} ${visa.json.payment?.authCode}`);
const declined = await call('POST', '/api/sales/checkout', cashier, card('4000000000000002'));
check('declined card is 402 PAYMENT_DECLINED', declined.status === 402 && declined.json.code === 'PAYMENT_DECLINED', declined.json.detail);
const outage = await call('POST', '/api/sales/checkout', cashier, card('4000000000000119'));
check('gateway outage fails cleanly', outage.status >= 500 || outage.status === 402, `status=${outage.status} code=${outage.json.code}`);
const stockAfterFailures = (await call('GET', '/api/inventory/batches/sellable?limit=100', cashier)).json.find((b) => b.id === pandesal.id);
check('failed card sales returned their stock', stockAfterFailures.quantity === after.quantity - 1, `${after.quantity} -> ${stockAfterFailures.quantity}`);

const priced = await call('POST', '/api/sales/checkout', cashier, { ...card('4242424242424242'), expectedTotal: 4 });
check('stale price is refused before payment', priced.status === 409 && priced.json.code === 'PRICE_CHANGED');

const forbidden = await call('GET', '/api/sales/reports/summary?from=2026-01-01&to=2026-12-31', cashier);
check('cashier cannot read reports', forbidden.status === 403);
const refund = await call('POST', `/api/sales/orders/${paid.json.id}/refund`, admin, { reason: 'Smoke test' });
check('admin refunds the cash sale', refund.status === 200 && refund.json.status === 'REFUNDED');
const restored = (await call('GET', '/api/inventory/batches/sellable?limit=100', cashier)).json.find((b) => b.id === pandesal.id);
check('refund returns the items to stock', restored.quantity === stockAfterFailures.quantity + 3);

const summary = await call('GET', `/api/sales/reports/summary?from=${new Date(Date.now() - 6 * 864e5).toISOString().slice(0, 10)}&to=${new Date().toISOString().slice(0, 10)}`, admin);
check('7-day summary has demo history', summary.status === 200 && summary.json.orders > 0, `orders=${summary.json.orders} revenue=${summary.json.revenue}`);
const ledger = await call('GET', `/api/inventory/movements?productId=${pandesal.productId}&size=5`, admin);
check('write-offs and sales record a unit price', ledger.status === 200 && ledger.json.content.some((m) => m.kind === 'SOLD' && m.unitPrice === 5));
const activity = await call('GET', '/api/sales/activity?size=3', admin);
check('activity log records sales', activity.status === 200 && activity.json.content.length > 0, activity.json.content?.[0]?.activity);

for (const path of ['/api/inventory/internal/deductions', '/internal/deductions', '/oauth2/token', '/actuator/prometheus', '/api/sales/actuator/health']) {
  const r = await fetch(base + path, { method: 'POST' });
  check(`edge does not expose ${path}`, r.status === 404 || r.status === 405 || r.status === 401 || r.status === 403, `status=${r.status}`);
}
const spa = await fetch(base + '/orders/1');
check('deep links serve the Angular app', spa.status === 200 && (await spa.text()).includes('<eb-root'));
const info = await (await fetch(base + '/build-info.json')).json();
check('build stamp is served', !!info.builtAt, `commit=${info.commit}`);
console.log(out.join('\n'));
process.exitCode = out.some((line) => line.startsWith('FAIL')) ? 1 : 0;

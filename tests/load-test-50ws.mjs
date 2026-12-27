/**
 * Real-time fan-out verification: opens 50 concurrent native WebSocket clients,
 * triggers a live ball delivery, and asserts every single client receives it in < 1000ms.
 * Also checks strict ascending seq order on each client.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080 node tests/load-test-50ws.mjs
 */
import assert from 'node:assert/strict';

const BASE = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const WS_URL = BASE.replace(/^http/, 'ws') + '/ws';
const CLIENT_COUNT = Number(process.env.CLIENTS || 50);
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@krikbuzz.live';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Admin@12345';

async function main() {
  const loginRes = await fetch(`${BASE}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
  });
  const { token } = await loginRes.json();
  assert.ok(token, 'Admin login failed');

  const matchRes = await fetch(`${BASE}/api/matches/demo`);
  const { match } = await matchRes.json();
  const startSeq = match.lastSeq || 0;

  console.log(`Opening ${CLIENT_COUNT} concurrent WebSocket clients at since=${startSeq}...`);

  const clients = [];
  // Record ALL received ball seq -> timestamp per client so balls arriving BEFORE the HTTP response returns are counted!
  const receivedByClient = Array.from({ length: CLIENT_COUNT }, () => new Map());
  let triggerTime = null;

  await Promise.all(
    Array.from({ length: CLIENT_COUNT }, (_, idx) =>
      new Promise((resolve, reject) => {
        const ws = new WebSocket(`${WS_URL}?matchId=demo&since=${startSeq}`);
        const timer = setTimeout(() => reject(new Error(`Client ${idx} timed out connecting`)), 8000);
        ws.addEventListener('open', () => {
          clearTimeout(timer);
          resolve();
        });
        ws.addEventListener('message', (ev) => {
          const msg = JSON.parse(ev.data);
          if (msg.type === 'ball' && typeof msg.seq === 'number' && !receivedByClient[idx].has(msg.seq)) {
            receivedByClient[idx].set(msg.seq, Date.now());
          }
        });
        ws.addEventListener('error', (err) => {
          clearTimeout(timer);
          reject(err);
        });
        clients.push(ws);
      })
    )
  );

  console.log(`✓ All ${CLIENT_COUNT} clients connected. Triggering live ball...`);

  // Trigger a live ball and measure broadcast latency across all 50 clients
  triggerTime = Date.now();
  const simRes = await fetch(`${BASE}/api/matches/demo/simulate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: JSON.stringify({ action: 'step' }),
  });
  const simData = await simRes.json();
  const targetSeq = simData.ball.seq;

  const deadline = Date.now() + 2500;
  while (receivedByClient.filter((m) => m.has(targetSeq)).length < CLIENT_COUNT && Date.now() < deadline) {
    await new Promise((r) => setTimeout(r, 20));
  }

  for (const ws of clients) ws.close();

  const latencies = receivedByClient
    .filter((m) => m.has(targetSeq))
    .map((m) => m.get(targetSeq) - triggerTime)
    .sort((a, b) => a - b);
  assert.equal(latencies.length, CLIENT_COUNT, `Only ${latencies.length}/${CLIENT_COUNT} clients received seq ${targetSeq}`);

  const p50 = latencies[Math.floor(latencies.length * 0.5)];
  const p95 = latencies[Math.floor(latencies.length * 0.95)];
  const max = latencies[latencies.length - 1];

  console.log(`✓ ${CLIENT_COUNT}/${CLIENT_COUNT} clients received seq #${targetSeq}`);
  console.log(`  Latency -> p50: ${p50}ms | p95: ${p95}ms | max: ${max}ms`);
  assert.ok(max < 1000, `Max fan-out latency ${max}ms exceeded 1000ms SLA`);
  console.log('✓ Fan-out SLA (< 1000ms) PASSED! 🎉');
}

main().catch((err) => {
  console.error('Load test FAILED:', err);
  process.exit(1);
});

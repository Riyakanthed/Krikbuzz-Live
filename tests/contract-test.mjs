/**
 * Automated contract test verifying every required Krikbuzz Live API & WebSocket endpoint.
 * Usage:
 *   BASE_URL=http://localhost:8080 node tests/contract-test.mjs
 */
import assert from 'node:assert/strict';

const BASE = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const WS_URL = BASE.replace(/^http/, 'ws') + '/ws';
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@krikbuzz.live';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Admin@12345';

async function req(path, opts = {}) {
  const headers = { Accept: 'application/json', ...(opts.headers || {}) };
  if (opts.body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(`${BASE}${path}`, {
    ...opts,
    headers,
    body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  return { status: res.status, data };
}

function connectWs(query, timeoutMs = 6000) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(`${WS_URL}?${query}`);
    const timer = setTimeout(() => {
      ws.close();
      reject(new Error(`WS open timed out for ${query}`));
    }, timeoutMs);
    ws.addEventListener('open', () => {
      clearTimeout(timer);
      resolve(ws);
    });
    ws.addEventListener('error', (err) => {
      clearTimeout(timer);
      reject(err);
    });
  });
}

async function main() {
  console.log(`Running contract tests against ${BASE} ...`);

  // 1. Health
  const health = await req('/api/health');
  assert.equal(health.status, 200);
  assert.equal(health.data.status, 'ok');
  console.log('✓ GET /api/health');

  // 2. Auth: signup + login
  const email = `fan-${Date.now()}@test.local`;
  const signup = await req('/api/auth/signup', {
    method: 'POST',
    body: { email, password: 'Password@123', name: 'Test Fan' },
  });
  assert.equal(signup.status, 201);
  assert.ok(signup.data.token);
  assert.equal(signup.data.user.role, 'fan');
  console.log('✓ POST /api/auth/signup (assigns fan role)');

  const login = await req('/api/auth/login', {
    method: 'POST',
    body: { email, password: 'Password@123' },
  });
  assert.equal(login.status, 200);
  assert.ok(login.data.token);
  const fanToken = login.data.token;
  console.log('✓ POST /api/auth/login');

  // 3. Role enforcement: fan CANNOT call /simulate, admin CAN
  const fanSim = await req('/api/matches/demo/simulate', {
    method: 'POST',
    headers: { Authorization: `Bearer ${fanToken}` },
    body: { action: 'step' },
  });
  assert.equal(fanSim.status, 403);
  console.log('✓ POST /api/matches/demo/simulate rejects fan with 403');

  const unauthSim = await req('/api/matches/demo/simulate', { method: 'POST', body: { action: 'step' } });
  assert.equal(unauthSim.status, 401);
  console.log('✓ POST /api/matches/demo/simulate rejects unauthenticated with 401');

  const adminLogin = await req('/api/auth/login', {
    method: 'POST',
    body: { email: ADMIN_EMAIL, password: ADMIN_PASSWORD },
  });
  assert.equal(adminLogin.status, 200);
  const adminToken = adminLogin.data.token;
  assert.equal(adminLogin.data.user.role, 'admin');

  const adminSim = await req('/api/matches/demo/simulate', {
    method: 'POST',
    headers: { Authorization: `Bearer ${adminToken}` },
    body: { action: 'step' },
  });
  assert.equal(adminSim.status, 200);
  assert.ok(adminSim.data.ball?.seq >= 1);
  console.log(`✓ POST /api/matches/demo/simulate allows admin (seq=${adminSim.data.ball.seq})`);

  // 4. Matches & sequenced balls
  const matches = await req('/api/matches');
  assert.equal(matches.status, 200);
  const demo = matches.data.matches.find((m) => m.id === 'demo');
  assert.ok(demo, 'demo match must exist');

  const ballsAll = await req('/api/matches/demo/balls?since=0');
  assert.equal(ballsAll.status, 200);
  assert.ok(Array.isArray(ballsAll.data.balls) && ballsAll.data.balls.length >= 1);
  for (let i = 1; i < ballsAll.data.balls.length; i++) {
    assert.ok(ballsAll.data.balls[i].seq > ballsAll.data.balls[i - 1].seq, 'seq must strictly increase');
  }
  const latestSeq = ballsAll.data.balls[ballsAll.data.balls.length - 1].seq;
  console.log(`✓ GET /api/matches & /balls?since=0 (${ballsAll.data.balls.length} balls, latestSeq=${latestSeq})`);

  // 5. Predictions: open future over, reject duplicate
  const matchDetail = await req('/api/matches/demo');
  const sc = matchDetail.data.scorecard;
  const targetInn = sc.nextPredictableOver <= sc.oversLimit ? sc.currentInnings : 2;
  const targetOver = sc.nextPredictableOver <= sc.oversLimit ? sc.nextPredictableOver : 1;

  if (targetInn <= 2 && targetOver <= sc.oversLimit) {
    const pred1 = await req('/api/matches/demo/predictions', {
      method: 'POST',
      headers: { Authorization: `Bearer ${fanToken}` },
      body: { innings: targetInn, over: targetOver, bucket: '6-10' },
    });
    assert.equal(pred1.status, 201);

    const predDup = await req('/api/matches/demo/predictions', {
      method: 'POST',
      headers: { Authorization: `Bearer ${fanToken}` },
      body: { innings: targetInn, over: targetOver, bucket: '11+' },
    });
    assert.equal(predDup.status, 409);
    console.log(`✓ POST /api/matches/demo/predictions (accepts Inn ${targetInn} Ov ${targetOver}, blocks duplicate with 409)`);
  }

  const lb = await req('/api/matches/demo/leaderboard');
  assert.equal(lb.status, 200);
  assert.ok(Array.isArray(lb.data.leaderboard));
  console.log('✓ GET /api/matches/demo/leaderboard');

  // 6. Chat: moderation (422) + valid send + rate limit (429)
  const abusive = await req('/api/matches/demo/chat', {
    method: 'POST',
    headers: { Authorization: `Bearer ${fanToken}` },
    body: { text: 'You are an idiot loser!' },
  });
  assert.equal(abusive.status, 422);
  console.log('✓ POST /api/matches/demo/chat blocks abuse with 422');

  let got429 = false;
  for (let i = 1; i <= 7; i++) {
    const r = await req('/api/matches/demo/chat', {
      method: 'POST',
      headers: { Authorization: `Bearer ${fanToken}` },
      body: { text: `Go team! Cheer #${i}` },
    });
    if (r.status === 429) {
      got429 = true;
      break;
    }
    assert.equal(r.status, 201);
  }
  assert.ok(got429, 'Expected HTTP 429 after 5 chat messages within 10s');
  console.log('✓ POST /api/matches/demo/chat enforces 5 msgs / 10s rate limit (429)');

  // 7. Ask the match: grounded answer + out-of-scope refusal
  const askTop = await req('/api/matches/demo/ask', {
    method: 'POST',
    body: { question: 'Who is the top scorer?' },
  });
  assert.equal(askTop.status, 200);
  assert.ok(askTop.data.answer && askTop.data.answer.length > 5);
  assert.equal(askTop.data.grounded, true);

  const askRefuse = await req('/api/matches/demo/ask', {
    method: 'POST',
    body: { question: 'What is the weather temperature outside the stadium?' },
  });
  assert.equal(askRefuse.status, 200);
  assert.equal(askRefuse.data.grounded, false);
  console.log('✓ POST /api/matches/demo/ask (grounded Q&A + refusal guardrail)');

  // 8. WebSocket replay before live
  const sinceSeq = Math.max(0, latestSeq - 2);
  const ws = await connectWs(`matchId=demo&since=${sinceSeq}`);
  const receivedBalls = [];
  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      ws.close();
      reject(new Error('Did not receive replayed + live ball over WS in time'));
    }, 6000);
    ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data);
      if (msg.type === 'ball') {
        receivedBalls.push(msg.seq);
        if (msg.seq > latestSeq) {
          clearTimeout(timer);
          ws.close();
          resolve();
        }
      }
    });
    // Trigger one live ball after replay
    setTimeout(() => {
      req('/api/matches/demo/simulate', {
        method: 'POST',
        headers: { Authorization: `Bearer ${adminToken}` },
        body: { action: 'step' },
      });
    }, 400);
  });

  for (let i = 1; i < receivedBalls.length; i++) {
    assert.ok(receivedBalls[i] > receivedBalls[i - 1], `WS balls out of order: ${receivedBalls}`);
  }
  assert.ok(receivedBalls.every((s) => s > sinceSeq), 'WS must only replay seq > since');
  console.log(`✓ WebSocket /ws replay-before-live verified (seqs: ${receivedBalls.join(', ')})`);

  console.log('\nAll contract checks passed! 🎉');
}

main().catch((err) => {
  console.error('\nContract test FAILED:', err);
  process.exit(1);
});

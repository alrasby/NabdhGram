import assert from 'node:assert/strict';
import { once } from 'node:events';
import { test } from 'node:test';
import { WebSocket } from 'ws';
import { createReviewSandbox } from './server.mjs';

const origin = 'https://review.example.test';
const reviewer = 'local-fixture-reviewer';
const partner = 'local-fixture-partner';

function createClient(server, browserOrigin = origin) {
  const ws = new WebSocket(`ws://127.0.0.1:${server.address().port}/socket`, { origin: browserOrigin });
  const events = [];
  let wake;
  ws.on('message', (data, binary) => {
    events.push(binary ? { type: 'audio', bytes: data } : JSON.parse(data.toString()));
    wake?.();
  });
  return {
    ws,
    send: (type, args = {}) => ws.send(JSON.stringify({ type, ...args })),
    async event(type) {
      while (!events.some(item => item.type === type)) {
        await new Promise(resolve => { wake = resolve; });
      }
      return events.splice(events.findIndex(item => item.type === type), 1)[0];
    },
  };
}

test('real two-party messaging, voice media, and server-assisted review', { timeout: 7000 }, async t => {
  const server = createReviewSandbox({ RENDER_EXTERNAL_URL: origin, REVIEW_PASSWORD: reviewer, PARTNER_PASSWORD: partner });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const clients = [];
  t.after(async () => {
    for (const client of clients) client.ws.terminate();
    await new Promise(resolve => server.close(resolve));
  });
  const page = await fetch(`http://127.0.0.1:${server.address().port}/`);
  assert.equal(page.status, 200);
  assert.equal(page.headers.get('cache-control'), 'no-store');
  assert.match(page.headers.get('content-security-policy'), /connect-src wss:\/\/review\.example\.test/);

  const denied = createClient(server, 'https://other.example.test');
  clients.push(denied);
  const [error] = await once(denied.ws, 'error');
  assert.match(error.message, /403/);
  const signedOut = createClient(server);
  clients.push(signedOut);
  await once(signedOut.ws, 'open');
  signedOut.send('auth', { role: 'reviewer', password: 'invalid' });
  const [reason] = await once(signedOut.ws, 'close');
  assert.equal(reason, 1008);

  const a = createClient(server);
  const b = createClient(server);
  clients.push(a, b);
  await Promise.all([once(a.ws, 'open'), once(b.ws, 'open')]);
  a.send('auth', { role: 'reviewer', password: reviewer });
  assert.deepEqual(await a.event('ready'), { type: 'ready', role: 'reviewer', online: false });
  b.send('auth', { role: 'partner', password: partner });
  assert.deepEqual(await b.event('ready'), { type: 'ready', role: 'partner', online: true });
  assert.deepEqual(await a.event('presence'), { type: 'presence', online: true });

  a.send('text', { target: 'peer', text: 'رسالة مرسلة من جهاز المراجعة' });
  const delivered = await b.event('message');
  assert.equal(delivered.text, 'رسالة مرسلة من جهاز المراجعة');
  assert.deepEqual(await a.event('message'), delivered);
  b.send('text', { target: 'peer', text: 'Test partner reply' });
  assert.equal((await a.event('message')).text, 'Test partner reply');

  a.send('invite', { target: 'peer' });
  await a.event('ringing');
  assert.equal((await b.event('incoming')).from, 'reviewer');
  b.send('accept');
  await Promise.all([a.event('active'), b.event('active')]);
  const start = Buffer.alloc(640, 0x19);
  const reply = Buffer.alloc(640, 0x5b);
  a.ws.send(start);
  b.ws.send(reply);
  assert.deepEqual((await a.event('audio')).bytes, reply);
  assert.deepEqual((await b.event('audio')).bytes, start);
  b.send('end');
  await Promise.all([a.event('ended'), b.event('ended')]);

  a.send('text', { target: 'test', text: 'Echo test' });
  await a.event('message');
  assert.deepEqual(await a.event('message'), {
    type: 'message', from: 'test', text: 'Echo test', loopback: true,
  });
  a.send('invite', { target: 'test' });
  await a.event('active');
  a.ws.send(start);
  assert.deepEqual((await a.event('audio')).bytes, start);
  a.send('end');
  await a.event('ended');
});

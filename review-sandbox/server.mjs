import { createHash, timingSafeEqual } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { pathToFileURL } from 'node:url';
import { WebSocket, WebSocketServer } from 'ws';

const maxFrame = 4096;
const audioFrameBytes = 640; // 20 ms of mono PCM16 at 16 kHz
const content = new Map([
  ['/', ['index.html', 'text/html; charset=utf-8']],
  ['/review.css', ['review.css', 'text/css; charset=utf-8']],
  ['/review.js', ['review.js', 'text/javascript; charset=utf-8']],
  ['/pcm.js', ['pcm.js', 'text/javascript; charset=utf-8']],
].map(([path, [name, type]]) => [path, [readFileSync(new URL(`./public/${name}`, import.meta.url)), type]]));

function digest(value) {
  return createHash('sha256').update(value).digest();
}

export function createReviewSandbox(env = process.env) {
  const configuredOrigin = env.REVIEW_ORIGIN || env.RENDER_EXTERNAL_URL;
  if (!configuredOrigin) throw new Error('Set REVIEW_ORIGIN to the public HTTPS origin');
  const origin = new URL(configuredOrigin).origin;
  if (origin !== configuredOrigin || !origin.startsWith('https://')) {
    throw new Error('The review service must have an exact HTTPS origin');
  }
  const reviewer = env.REVIEW_PASSWORD;
  const partner = env.PARTNER_PASSWORD;
  if (!reviewer || !partner || reviewer.length < 16 || partner.length < 16 || reviewer === partner) {
    throw new Error('Set two distinct test account passwords of at least 16 characters');
  }
  const passwords = new Map([['reviewer', digest(reviewer)], ['partner', digest(partner)]]);
  const sessions = new Map();
  const socketServer = new WebSocketServer({ noServer: true, maxPayload: maxFrame, perMessageDeflate: false });
  let call;
  const server = createServer((req, res) => {
    if (req.method !== 'GET') {
      res.writeHead(405).end();
      return;
    }
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    if (req.url === '/health') {
      res.writeHead(200, { 'Content-Type': 'text/plain' }).end('ok');
      return;
    }
    const asset = content.get(req.url);
    if (!asset) {
      res.writeHead(404).end();
      return;
    }
    const websocketOrigin = origin.replace(/^https:/, 'wss:');
    res.setHeader('Content-Security-Policy',
      `default-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; connect-src ${websocketOrigin}; frame-ancestors 'none'; form-action 'none'; base-uri 'none'`);
    res.setHeader('Permissions-Policy', 'microphone=(self), camera=()');
    res.writeHead(200, { 'Content-Type': asset[1] }).end(asset[0]);
  });
  server.on('upgrade', (req, socket, head) => {
    if (req.url !== '/socket' || req.headers.origin !== origin || socketServer.clients.size >= 24) {
      socket.end('HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n');
      return;
    }
    socketServer.handleUpgrade(req, socket, head, ws => socketServer.emit('connection', ws));
  });

  function send(ws, type, data = {}) {
    if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type, ...data }));
  }

  function peerOf(ws) {
    return sessions.get(ws.role === 'reviewer' ? 'partner' : 'reviewer');
  }

  function authentication(ws, message) {
    const password = passwords.get(message.role);
    if (message.type !== 'auth' || !password || typeof message.password !== 'string'
        || !timingSafeEqual(password, digest(message.password))) {
      ws.close(1008, 'Invalid review sign-in');
    } else if (sessions.has(message.role)) {
      ws.close(1008, 'Review account already connected');
    } else {
      ws.role = message.role;
      sessions.set(ws.role, ws);
      send(ws, 'ready', { role: ws.role, online: Boolean(peerOf(ws)) });
      send(peerOf(ws), 'presence', { online: true });
    }
  }

  function endCall(reason) {
    if (!call) return;
    const { caller, callee, timer } = call;
    call = undefined;
    clearTimeout(timer);
    send(caller, 'ended', { reason });
    send(callee, 'ended', { reason });
  }

  function textMessage(ws, message) {
    if (typeof message.text !== 'string') return;
    const text = message.text.trim();
    if (!text || text.length > 500) return;
    const peer = peerOf(ws);
    if (message.target === 'peer' && !peer) {
      send(ws, 'unavailable');
      return;
    }
    send(ws, 'message', { from: ws.role, text });
    if (message.target === 'peer') send(peer, 'message', { from: ws.role, text });
    else send(ws, 'message', { from: 'test', text, loopback: true });
  }

  function invite(ws, target) {
    const peer = peerOf(ws);
    if (call || (target === 'peer' && !peer)) {
      send(ws, 'unavailable');
      return;
    }
    if (target === 'test') {
      call = { caller: ws, active: true, timer: setTimeout(() => endCall('timeout'), 120_000) };
      send(ws, 'active');
      return;
    }
    call = { caller: ws, callee: peer, active: false, timer: setTimeout(() => endCall('timeout'), 25_000) };
    send(ws, 'ringing');
    send(peer, 'incoming', { from: ws.role });
  }

  function handleMessage(ws, message) {
    if (!ws.role) {
      authentication(ws, message);
      return;
    }
    if (message.type === 'text' || message.type === 'invite') {
      if (message.target !== 'test' && message.target !== 'peer') return;
      if (message.type === 'text') textMessage(ws, message);
      else invite(ws, message.target);
      return;
    }
    if (!call || (call.caller !== ws && call.callee !== ws)) return;
    if (message.type === 'accept' && call.callee === ws && !call.active) {
      call.active = true;
      clearTimeout(call.timer);
      call.timer = setTimeout(() => endCall('timeout'), 120_000);
      send(call.caller, 'active');
      send(call.callee, 'active');
    } else if (message.type === 'end') {
      endCall('hangup');
    }
  }

  function audio(ws, chunk) {
    if (!call?.active || chunk.length !== audioFrameBytes) return;
    const to = call.caller === ws ? call.callee ?? ws : call.callee === ws ? call.caller : null;
    if (to?.readyState === WebSocket.OPEN && to.bufferedAmount < audioFrameBytes * 10) {
      to.send(chunk, { binary: true });
    }
  }

  socketServer.on('connection', ws => {
    let limitStart = Date.now();
    let commands = 0;
    let frames = 0;
    ws.alive = true;
    ws.on('pong', () => { ws.alive = true; });
    ws.on('error', () => ws.terminate());
    const authDeadline = setTimeout(() => {
      if (!ws.role) ws.close(1008, 'Sign-in time expired');
    }, 8000);
    ws.on('message', (data, binary) => {
      const now = Date.now();
      if (now - limitStart >= 1000) {
        limitStart = now;
        commands = 0;
        frames = 0;
      }
      if (binary) {
        if (ws.role && ++frames <= 90) audio(ws, data);
        return;
      }
      if (++commands > 12) {
        ws.close(1008, 'Too many requests');
        return;
      }
      let message;
      try {
        message = JSON.parse(data.toString());
      } catch {
        ws.close(1007, 'Invalid request');
        return;
      }
      if (message && typeof message === 'object') handleMessage(ws, message);
      if (ws.role) clearTimeout(authDeadline);
    });
    ws.on('close', () => {
      clearTimeout(authDeadline);
      if (!ws.role || sessions.get(ws.role) !== ws) return;
      sessions.delete(ws.role);
      if (call?.caller === ws || call?.callee === ws) endCall('offline');
      send(peerOf(ws), 'presence', { online: false });
    });
  });

  const heartbeat = setInterval(() => {
    for (const ws of socketServer.clients) {
      if (!ws.alive) ws.terminate();
      else {
        ws.alive = false;
        ws.ping();
      }
    }
  }, 15000);
  heartbeat.unref();
  server.on('close', () => {
    clearInterval(heartbeat);
    endCall('offline');
    for (const ws of socketServer.clients) ws.terminate();
    socketServer.close();
  });
  return server;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const server = createReviewSandbox();
  server.listen(Number(process.env.PORT || 8080), '0.0.0.0');
}

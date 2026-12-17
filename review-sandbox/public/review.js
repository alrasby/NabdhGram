const copy = {
  en: {
    scope: 'Play review environment. It connects only to test accounts, outside Telegram.',
    account: 'Test account', reviewer: 'Reviewer', partner: 'Test partner', password: 'Review password',
    signIn: 'Sign in', signOut: 'Sign out', target: 'Conversation', assistant: 'Test assistant',
    echo: 'The test assistant returns your text and audio through the review server. Select Test partner to reach a second signed-in device.',
    message: 'Message', messages: 'Messages', send: 'Send', call: 'Start voice call', answer: 'Answer', end: 'End call',
    connecting: 'Connecting…', connected: 'Connected to review server', online: 'Test partner is online',
    offline: 'Test partner is offline', rejected: 'Sign-in failed or this account is already open.',
    disconnected: 'Disconnected. Sign in again to reconnect.', incoming: 'Incoming voice call',
    ringing: 'Calling test partner…', active: 'Voice call connected', ended: 'Call ended',
    unavailable: 'Test partner or call is unavailable.', mic: 'Microphone access or audio recording is unavailable.',
    echoReply: 'Test assistant returned:',
  },
  ar: {
    scope: 'بيئة مراجعة Google Play. تتصل بحسابات الاختبار فقط، خارج تيليجرام.',
    account: 'حساب الاختبار', reviewer: 'المراجع', partner: 'طرف الاختبار', password: 'كلمة مرور المراجعة',
    signIn: 'دخول', signOut: 'خروج', target: 'المحادثة', assistant: 'مساعد الاختبار',
    echo: 'يعيد مساعد الاختبار نشر النص والصوت عبر خادم المراجعة. اختر طرف الاختبار للاتصال بجهاز ثانٍ سجّل الدخول.',
    message: 'رسالة', messages: 'الرسائل', send: 'إرسال', call: 'بدء مكالمة صوتية', answer: 'رد', end: 'إنهاء المكالمة',
    connecting: 'جارٍ الاتصال…', connected: 'متصل بخادم المراجعة', online: 'طرف الاختبار متصل',
    offline: 'طرف الاختبار غير متصل', rejected: 'تعذّر الدخول أو الحساب مفتوح بالفعل.',
    disconnected: 'انقطع الاتصال. سجّل الدخول مجددًا.', incoming: 'مكالمة صوتية واردة',
    ringing: 'جارٍ الاتصال بطرف الاختبار…', active: 'المكالمة متصلة', ended: 'انتهت المكالمة',
    unavailable: 'طرف الاختبار أو المكالمة غير متاح.', mic: 'تعذّر الوصول إلى الميكروفون أو بدء التسجيل.',
    echoReply: 'أعاد مساعد الاختبار:',
  },
};
const $ = id => document.getElementById(id);
let language = navigator.language.startsWith('ar') ? 'ar' : 'en';
let status = '';
let socket;
let role;
let callState = 'idle';
let microphone;
let audioContext;
let mediaGeneration = 0;
let captureNode;
let nextPlayback = 0;
const playing = new Set();

function setStatus(key) {
  status = key;
  $('status').textContent = copy[language][key] || '';
}

function translateUi() {
  document.documentElement.lang = language;
  document.documentElement.dir = language === 'ar' ? 'rtl' : 'ltr';
  for (const element of document.querySelectorAll('[data-copy]')) {
    element.textContent = copy[language][element.dataset.copy];
  }
  for (const element of document.querySelectorAll('[data-aria]')) {
    element.setAttribute('aria-label', copy[language][element.dataset.aria]);
  }
  $('message').placeholder = copy[language].message;
  $('language').textContent = language === 'en' ? 'العربية' : 'English';
  setStatus(status);
}

function send(type, data = {}) {
  if (socket?.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ type, ...data }));
}

function setCall(state) {
  callState = state;
  $('dial').disabled = state !== 'idle';
  $('target').disabled = state !== 'idle';
  $('answer').hidden = state !== 'incoming';
  $('end').hidden = state === 'idle';
}

function stopAudio() {
  mediaGeneration++;
  for (const playingSource of playing) playingSource.stop();
  playing.clear();
  captureNode?.disconnect();
  captureNode = undefined;
  microphone?.getTracks().forEach(track => track.stop());
  microphone = undefined;
  if (audioContext) audioContext.close().catch(() => {});
  audioContext = undefined;
  nextPlayback = 0;
}

async function openAudio() {
  const generation = ++mediaGeneration;
  const context = new AudioContext({ sampleRate: 16000, latencyHint: 'interactive' });
  audioContext = context;
  try {
    await context.resume();
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true },
    });
    if (generation !== mediaGeneration) {
      stream.getTracks().forEach(track => track.stop());
      return false;
    }
    microphone = stream;
    if (context.sampleRate !== 16000) throw new Error('Unsupported sample rate');
    await context.audioWorklet.addModule('/pcm.js');
    if (generation !== mediaGeneration) return false;
    captureNode = new AudioWorkletNode(context, 'review-pcm');
    captureNode.port.onmessage = ({ data }) => {
      if (callState === 'active' && socket?.readyState === WebSocket.OPEN && socket.bufferedAmount < 6400) {
        socket.send(data);
      }
    };
    const silent = context.createGain();
    silent.gain.value = 0;
    context.createMediaStreamSource(stream).connect(captureNode).connect(silent).connect(context.destination);
    return true;
  } catch (error) {
    if (generation !== mediaGeneration) return false;
    stopAudio();
    throw error;
  }
}

function play(chunk) {
  const context = audioContext;
  if (!context || callState !== 'active' || chunk.byteLength !== 640) return;
  if (nextPlayback > context.currentTime + .25) return;
  const pcm = new Int16Array(chunk);
  const buffer = context.createBuffer(1, pcm.length, 16000);
  const output = buffer.getChannelData(0);
  for (let i = 0; i < pcm.length; i++) output[i] = pcm[i] / 32768;
  const source = context.createBufferSource();
  source.buffer = buffer;
  source.connect(context.destination);
  nextPlayback = Math.max(nextPlayback, context.currentTime + .025);
  source.onended = () => playing.delete(source);
  playing.add(source);
  source.start(nextPlayback);
  nextPlayback += .020;
}

function appendMessage(message) {
  const item = document.createElement('li');
  const sender = message.loopback ? copy[language].echoReply
    : copy[language][message.from] ?? message.from;
  item.textContent = `${sender} — ${message.text}`;
  item.dir = 'auto';
  const list = $('messages');
  list.append(item);
  if (list.children.length > 100) list.firstChild.remove();
  list.scrollTop = list.scrollHeight;
}

function onMessage(event) {
  if (event.data instanceof ArrayBuffer) {
    play(event.data);
    return;
  }
  const message = JSON.parse(event.data);
  switch (message.type) {
    case 'ready':
      role = message.role;
      $('sign-in').hidden = true;
      $('chat').hidden = false;
      setStatus(message.online ? 'online' : 'connected');
      break;
    case 'presence':
      if (callState === 'idle') setStatus(message.online ? 'online' : 'offline');
      break;
    case 'message':
      appendMessage(message);
      break;
    case 'incoming':
      stopAudio();
      setCall('incoming');
      setStatus('incoming');
      break;
    case 'ringing':
      setStatus('ringing');
      break;
    case 'active':
      setCall('active');
      setStatus('active');
      break;
    case 'ended':
    case 'unavailable':
      stopAudio();
      setCall('idle');
      setStatus(message.type);
      break;
  }
}

$('sign-in').addEventListener('submit', event => {
  event.preventDefault();
  if (socket) return;
  setStatus('connecting');
  const account = $('account').value;
  let password = $('password').value;
  $('password').value = '';
  const connection = new WebSocket(`wss://${location.host}/socket`);
  socket = connection;
  connection.binaryType = 'arraybuffer';
  connection.addEventListener('open', () => {
    send('auth', { role: account, password });
    password = '';
  });
  connection.addEventListener('message', onMessage);
  connection.addEventListener('close', () => {
    password = '';
    const wasSignedIn = Boolean(role);
    socket = undefined;
    role = undefined;
    stopAudio();
    setCall('idle');
    $('messages').replaceChildren();
    $('message').value = '';
    $('sign-in').hidden = false;
    $('chat').hidden = true;
    setStatus(wasSignedIn ? 'disconnected' : 'rejected');
  });
});

$('compose').addEventListener('submit', event => {
  event.preventDefault();
  const text = $('message').value.trim();
  if (!text) return;
  send('text', { target: $('target').value, text });
  $('message').value = '';
});

async function startCall(answer) {
  if (callState !== (answer ? 'incoming' : 'idle')) return;
  setCall('preparing');
  try {
    if (await openAudio()) {
      send(answer ? 'accept' : 'invite', { target: $('target').value });
    }
  } catch {
    send('end');
    setCall('idle');
    setStatus('mic');
  }
}

function hangUp() {
  send('end');
  stopAudio();
  setCall('idle');
  setStatus('ended');
}

$('dial').addEventListener('click', () => startCall(false));
$('answer').addEventListener('click', () => startCall(true));
$('end').addEventListener('click', hangUp);
$('logout').addEventListener('click', () => socket?.close(1000));
$('language').addEventListener('click', () => {
  language = language === 'en' ? 'ar' : 'en';
  translateUi();
});
document.addEventListener('visibilitychange', () => {
  if (document.hidden && callState !== 'idle') hangUp();
});
window.addEventListener('nabdh-review-pause', () => {
  if (callState !== 'idle') hangUp();
});
window.addEventListener('pagehide', () => {
  stopAudio();
  socket?.close(1000);
});
translateUi();

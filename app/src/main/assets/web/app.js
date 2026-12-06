(() => {
  'use strict';

  const token = new URLSearchParams(location.search).get('t');
  const statusEl = document.getElementById('status');
  const statusText = document.getElementById('statusText');
  const input = document.getElementById('input');
  const sendButton = document.getElementById('send');
  const hideButton = document.getElementById('hide');
  const enterSend = document.getElementById('enterSend');
  const countEl = document.getElementById('count');
  const lastEl = document.getElementById('last');

  let ws = null;
  let reconnectTimer = null;
  let attempts = 0;
  let stopped = false;
  let seq = 0;
  let pendingId = null;

  if (!token) {
    setStatus('expired', '缺少配对码，请重新扫码');
    sendButton.disabled = true;
    return;
  }

  const wsUrl = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws?t=${encodeURIComponent(token)}`;

  function setStatus(kind, text) {
    statusEl.className = 'status ' + kind;
    statusText.textContent = text;
  }

  function setLast(text) {
    lastEl.textContent = text;
  }

  function updateCount() {
    countEl.textContent = `${input.value.length} 字`;
  }

  function connect() {
    if (stopped) return;
    clearTimeout(reconnectTimer);
    setStatus('connecting', attempts === 0 ? '连接中…' : '重连中…');
    try {
      ws = new WebSocket(wsUrl);
    } catch (e) {
      scheduleReconnect();
      return;
    }

    ws.addEventListener('open', () => {
      attempts = 0;
      setStatus('ok', '已连接电视');
      ping();
    });

    ws.addEventListener('message', (event) => {
      let msg;
      try { msg = JSON.parse(event.data); } catch (e) { return; }
      if (!msg || msg.v !== 1) return;

      switch (msg.type) {
        case 'hello':
          setStatus('ok', '已连接电视');
          break;
        case 'state':
          if (typeof msg.clients === 'number' && msg.clients > 1) {
            setStatus('ok', `已连接电视 · ${msg.clients} 台手机`);
          }
          break;
        case 'ack':
          if (pendingId && msg.id === pendingId) {
            pendingId = null;
            setLast('已发送到电视');
          }
          break;
        case 'pong':
          break;
        case 'error':
          setStatus('error', msg.message || '电视处理失败');
          break;
        default:
          break;
      }
    });

    ws.addEventListener('close', (event) => {
      ws = null;
      if (stopped) return;
      if (event.code === 4401 || event.code === 4403) {
        stopped = true;
        setStatus('expired', '配对已失效，请重新扫码');
        sendButton.disabled = true;
        return;
      }
      scheduleReconnect();
    });

    ws.addEventListener('error', () => {
      // close 事件会继续处理重连
    });
  }

  function scheduleReconnect() {
    clearTimeout(reconnectTimer);
    attempts += 1;
    if (attempts > 6) {
      setStatus('error', '电视未响应，请确认键盘已打开');
      return;
    }
    const delay = Math.min(5000, 500 * Math.pow(1.6, attempts - 1));
    setStatus('connecting', '重连中…');
    reconnectTimer = setTimeout(connect, delay);
  }

  function send(payload) {
    if (!ws || ws.readyState !== WebSocket.OPEN) {
      setStatus('error', '尚未连接电视');
      return false;
    }
    ws.send(JSON.stringify(Object.assign({ v: 1 }, payload)));
    return true;
  }

  function sendText() {
    const text = input.value;
    if (!text) return;
    if (!ws || ws.readyState !== WebSocket.OPEN) {
      setStatus('error', '尚未连接电视');
      return;
    }

    const id = `m${++seq}`;
    const chunks = text.length > 4000 ? chunkText(text, 4000) : [text];
    let ok = true;
    chunks.forEach((chunk, index) => {
      if (!send({ type: 'text', id: index === chunks.length - 1 ? id : undefined, text: chunk })) {
        ok = false;
      }
    });
    if (!ok) return;

    pendingId = id;
    const preview = text.length > 60 ? text.slice(0, 60) + '…' : text;
    setLast('已发送：' + preview);
    input.value = '';
    updateCount();
    input.focus();
  }

  function chunkText(text, size) {
    const chunks = [];
    let index = 0;
    while (index < text.length) {
      let end = Math.min(index + size, text.length);
      // 避免把代理对拆开
      if (end < text.length && /[\uD800-\uDBFF]/.test(text[end - 1])) {
        end -= 1;
      }
      chunks.push(text.slice(index, end));
      index = end;
    }
    return chunks;
  }

  function sendAction(action) {
    return send({ type: 'action', action });
  }

  function sendKey(key) {
    return send({ type: 'key', key, repeat: 1 });
  }

  function ping() {
    if (ws && ws.readyState === WebSocket.OPEN) {
      send({ type: 'ping', ts: Date.now() });
    }
  }

  input.addEventListener('input', updateCount);

  input.addEventListener('keydown', (event) => {
    if (event.key === 'Enter' && !event.shiftKey && enterSend.checked) {
      event.preventDefault();
      sendText();
    }
  });

  sendButton.addEventListener('click', sendText);

  document.querySelectorAll('[data-key]').forEach((button) => {
    button.addEventListener('click', () => sendKey(button.dataset.key));
  });

  document.querySelectorAll('[data-action]').forEach((button) => {
    button.addEventListener('click', () => {
      sendAction(button.dataset.action);
    });
  });

  hideButton.addEventListener('click', () => {
    sendAction('HIDE');
    setLast('已请求收起电视键盘');
  });

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && (!ws || ws.readyState > 1)) {
      attempts = 0;
      connect();
    }
  });

  setInterval(ping, 25000);
  updateCount();
  connect();
})();

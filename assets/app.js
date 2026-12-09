'use strict';

/* ================= bridge ================= */
const MOCK = !window.Android;
const A = window.Android || mockBridge();
const $ = (s, r = document) => r.querySelector(s);
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const J = (s, d) => { try { const v = JSON.parse(s); return v === undefined ? d : v; } catch (e) { return d; } };
const ICON = p => MOCK ? mockIcon(p) : 'https://slide.icon/app/' + encodeURIComponent(p);
const haptic = () => { try { A.haptic(); } catch (e) { } };

/* ================= icons ================= */
const SVG = {
  prev: '<svg viewBox="0 0 24 24"><path d="M6 5h2v14H6zM20 5v14L9 12z"/></svg>',
  next: '<svg viewBox="0 0 24 24"><path d="M16 5h2v14h-2zM4 5v14l11-7z"/></svg>',
  play: '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>',
  pause: '<svg viewBox="0 0 24 24"><path d="M7 5h3.5v14H7zM13.5 5H17v14h-3.5z"/></svg>',
  chev: '<svg class="ic chev" viewBox="0 0 24 24"><path d="m9 6 6 6-6 6"/></svg>',
  plus: '<svg class="ic" viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg>',
  note: '<svg class="ic" viewBox="0 0 24 24" style="width:34px;height:34px"><path d="M9 18V6l11-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/></svg>',
  up: '<svg class="ic" viewBox="0 0 24 24"><path d="m6 15 6-6 6 6"/></svg>',
  open: '<svg class="ic" viewBox="0 0 24 24"><path d="M14 4h6v6M20 4l-9 9M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4"/></svg>',
  info: '<svg class="ic" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/></svg>',
  trash: '<svg class="ic" viewBox="0 0 24 24"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/></svg>',
  web: '<svg class="ic" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18"/></svg>',
};

function weatherSvg(kind) {
  const sun = '<defs><radialGradient id="wsun" cx=".4" cy=".35" r=".7"><stop offset="0" stop-color="#fff3b8"/><stop offset=".6" stop-color="#ffc94a"/><stop offset="1" stop-color="#ff9e2c"/></radialGradient>' +
    '<linearGradient id="wcl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#d9d2ff"/></linearGradient>' +
    '<radialGradient id="wmoon" cx=".4" cy=".35" r=".7"><stop offset="0" stop-color="#fffbe8"/><stop offset="1" stop-color="#d8cfff"/></radialGradient></defs>';
  const cloud = (x, y, s, o = 1) => `<g transform="translate(${x} ${y}) scale(${s})" opacity="${o}"><path fill="url(#wcl)" d="M12 34h30a10 10 0 0 0 0-20 13 13 0 0 0-24-3A11 11 0 0 0 12 34z" style="filter:drop-shadow(0 3px 4px rgba(60,40,140,.35))"/></g>`;
  const sunC = (x, y, r) => `<circle cx="${x}" cy="${y}" r="${r}" fill="url(#wsun)" style="filter:drop-shadow(0 0 6px rgba(255,200,80,.8))"/>`;
  const moon = (x, y) => `<path transform="translate(${x} ${y})" fill="url(#wmoon)" d="M14 0a14 14 0 1 0 14 16A11 11 0 0 1 14 0z"/>`;
  const drops = '<g stroke="#9fc4ff" stroke-width="2.6" stroke-linecap="round"><path d="M22 44l-3 6M32 44l-3 6M42 44l-3 6"/></g>';
  const bolt = '<path fill="#ffd34d" d="M33 40l-7 10h6l-3 8 9-11h-6l3-7z"/>';
  let body;
  switch (kind) {
    case 'sun': body = sunC(32, 26, 16); break;
    case 'moon': body = moon(20, 10); break;
    case 'partly': body = sunC(40, 18, 12) + cloud(4, 10, 1); break;
    case 'partly-night': body = moon(30, 4) + cloud(4, 10, 1); break;
    case 'rain': body = cloud(6, 2, 1) + drops; break;
    case 'storm': body = cloud(6, 2, 1) + bolt; break;
    case 'fog': body = cloud(6, 4, 1, .9) + '<g stroke="#fff" stroke-width="2.4" stroke-linecap="round" opacity=".8"><path d="M14 46h34M20 52h26"/></g>'; break;
    default: body = cloud(14, 4, .8, .7) + cloud(4, 12, 1);
  }
  return `<svg class="wx" viewBox="0 0 64 56">${sun}${body}</svg>`;
}
function wxInfo(code, day) {
  if (code === 0) return [day ? 'sun' : 'moon', 'Clear'];
  if (code === 1) return [day ? 'partly' : 'partly-night', 'Mostly clear'];
  if (code === 2) return [day ? 'partly' : 'partly-night', 'Partly cloudy'];
  if (code === 3) return ['cloud', 'Cloudy'];
  if (code === 45 || code === 48) return ['fog', 'Foggy'];
  if (code >= 51 && code <= 57) return ['rain', 'Drizzle'];
  if (code >= 61 && code <= 67) return ['rain', 'Rain'];
  if (code >= 71 && code <= 77) return ['cloud', 'Snow'];
  if (code >= 80 && code <= 82) return ['rain', 'Showers'];
  if (code >= 95) return ['storm', 'Thunderstorms'];
  return ['cloud', 'Cloudy'];
}

/* ================= categories ================= */
const CATS = [
  { id: 'all', name: 'All', sub: 'Everything in one place' },
  { id: 'work', name: 'Work', sub: 'Focus & create' },
  { id: 'life', name: 'Life', sub: 'Everyday essentials' },
  { id: 'creative', name: 'Creative', sub: 'Create & explore' },
  { id: 'tools', name: 'Tools', sub: 'Tune & fix' },
];
const RULES = [
  ['tools', /settings|calculat|clock|file|phone ?master|security|cleaner|play store|vending|compass|flashlight|download|backup|stk|sim tool|translate|lens|carlcare|xender|xshare|xos|update|theme|feedback|support|recorder|scanner|^google |^assistant/],
  ['work', /mail|gmail|outlook|docs|sheets|slides|drive|office|word|excel|powerpoint|teams|slack|zoom|meet|calendar|notes|keep|notion|linkedin|pdf|wps|github|trello|classroom|todo|tasks|termux/],
  ['creative', /camera|gallery|photo|music|audio|video|youtube|spotify|boomplay|audiomack|player|tiktok|snapchat|capcut|canva|editor|vskit|fm radio|radio|game|pinterest|lightroom|picsart|netflix|movie|\bfm\b/],
  ['life', /phone|dialer|contact|message|sms|whatsapp|telegram|facebook|instagram|messenger|twitter|threads|maps|uber|bolt|yego|momo|mtn|airtel|bank|pay|wallet|health|fit|food|jumia|shop|weather|news|chrome|browser|opera|firefox|irembo|bible|church/],
];
const SYS_CAT = { 0: 'creative', 1: 'creative', 2: 'creative', 3: 'creative', 4: 'life', 5: 'life', 6: 'life', 7: 'work' };
let overrides = J(localStorage.cats, {}) || {};
function catOf(app) {
  if (overrides[app.pkg]) return overrides[app.pkg];
  const text = app.label.toLowerCase() + ' ' + app.pkg.toLowerCase();
  for (const [c, re] of RULES) if (re.test(text)) return c;
  return SYS_CAT[app.cat] || 'tools';
}

/* ================= scenes for category cards ================= */
const SCENES = {
  all: `<svg viewBox="0 0 240 172" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="sa" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#3b2f9e"/><stop offset=".6" stop-color="#7a5ce0"/><stop offset="1" stop-color="#c58cf0"/></linearGradient></defs><rect width="240" height="172" fill="url(#sa)"/><path d="M-10 120 C 60 40, 140 150, 250 50" stroke="#9ff0ff" stroke-width="26" fill="none" opacity=".25"/><path d="M-10 140 C 70 70, 150 160, 250 80" stroke="#ffb6f0" stroke-width="14" fill="none" opacity=".3"/><g fill="#fff"><circle cx="30" cy="30" r="1.2"/><circle cx="80" cy="18" r="1"/><circle cx="150" cy="34" r="1.4"/><circle cx="200" cy="16" r="1"/><circle cx="220" cy="44" r="1.2"/><circle cx="110" cy="50" r=".9"/></g></svg>`,
  work: `<svg viewBox="0 0 240 172" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="sw" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2a4fae"/><stop offset="1" stop-color="#7aa6f0"/></linearGradient></defs><rect width="240" height="172" fill="url(#sw)"/><circle cx="178" cy="46" r="18" fill="#e8f0ff" opacity=".9"/><path d="M0 130 L50 80 L84 108 L130 60 L170 100 L210 74 L240 96 L240 172 L0 172Z" fill="#3c64c4" opacity=".9"/><path d="M0 150 L60 112 L110 140 L160 110 L240 146 L240 172 L0 172Z" fill="#2b4a9e"/><path d="M130 60 L142 74 L134 75 L146 86 L170 100Z M50 80 L60 92 L54 92 L64 100Z" fill="#fff" opacity=".6"/></svg>`,
  life: `<svg viewBox="0 0 240 172" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="sl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#6d5bc6"/><stop offset=".55" stop-color="#d993c4"/><stop offset="1" stop-color="#ffc59a"/></linearGradient><radialGradient id="slg" cx=".72" cy=".5" r=".5"><stop offset="0" stop-color="#ffe7b8"/><stop offset="1" stop-color="#ffe7b8" stop-opacity="0"/></radialGradient></defs><rect width="240" height="172" fill="url(#sl)"/><rect width="240" height="172" fill="url(#slg)"/><path d="M120 172 V92 a52 52 0 0 1 104 0 V172" fill="#f2c9b6" opacity=".55"/><path d="M134 172 V96 a38 38 0 0 1 76 0 V172" fill="#ffd9b0" opacity=".5"/><g transform="translate(166 70)"><path d="M-7 0h14l-2 18h-10z" fill="#5b3f6e"/><rect x="-5" y="3" width="10" height="12" rx="2" fill="#ffd36b" style="filter:drop-shadow(0 0 8px #ffcf6b)"/><path d="M0 -10v10" stroke="#5b3f6e" stroke-width="2"/></g><path d="M0 172 V140 C 30 128, 70 134, 110 150 V172Z" fill="#7a5a9e"/><g fill="#5a3f7e"><path d="M34 140 l8 -26 l8 26z"/><circle cx="42" cy="108" r="10"/><circle cx="52" cy="116" r="8"/><circle cx="32" cy="117" r="8"/><rect x="41" y="118" width="2" height="22"/></g></svg>`,
  creative: `<svg viewBox="0 0 240 172" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="sc" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#5a3fc8"/><stop offset=".55" stop-color="#a254d8"/><stop offset="1" stop-color="#f08ad0"/></linearGradient></defs><rect width="240" height="172" fill="url(#sc)"/><circle cx="60" cy="54" r="30" fill="#ffb3ec" opacity=".35"/><circle cx="190" cy="40" r="16" fill="#9ff0ff" opacity=".45"/><path d="M0 120 C 40 90, 80 150, 130 110 S 210 90, 240 120 V172 H0Z" fill="#7b3fc4" opacity=".75"/><path d="M0 145 C 50 120, 100 170, 150 140 S 220 130, 240 146 V172 H0Z" fill="#5a2fa8"/><path d="M0 120 C 40 90, 80 150, 130 110 S 210 90, 240 120" stroke="#fff" stroke-opacity=".5" fill="none"/></svg>`,
  tools: `<svg viewBox="0 0 240 172" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="st" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#1d5d86"/><stop offset="1" stop-color="#47c0c9"/></linearGradient></defs><rect width="240" height="172" fill="url(#st)"/><g fill="none" stroke="#fff" stroke-opacity=".35" stroke-width="2"><circle cx="170" cy="60" r="34"/><circle cx="170" cy="60" r="20"/><path d="M170 18v12M170 90v12M128 60h12M200 60h12"/></g><path d="M0 140 L60 110 L120 130 L180 100 L240 124 V172 H0Z" fill="#1f6c8e" opacity=".8"/><path d="M0 156 L80 134 L160 154 L240 140 V172 H0Z" fill="#185877"/></svg>`,
};

/* ================= state ================= */
let apps = [];
let dockMap = {};
let is24 = false;
let resumed = true;
let media = {};
let ctl = {};

function setInsets(top, bottom, kb) {
  const s = document.documentElement.style;
  s.setProperty('--top', Math.max(top, 20) + 'px');
  s.setProperty('--bottom', bottom + 'px');
  s.setProperty('--kb', (kb || 0) + 'px');
}

/* ================= clock ================= */
function renderClock() {
  const d = new Date();
  let h = d.getHours();
  if (!is24) { h = h % 12; if (h === 0) h = 12; }
  const m = String(d.getMinutes()).padStart(2, '0');
  const t = (is24 ? String(h).padStart(2, '0') : h) + ':' + m;
  const c = $('#clock');
  if (c.textContent !== t) c.textContent = t;
  const ds = d.toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric' });
  if ($('#date').textContent !== ds) { $('#date').textContent = ds; renderToday(); }
  if ($('#shTime').textContent !== t) $('#shTime').textContent = t;
  const sd = d.toLocaleDateString('en-US', { weekday: 'long', month: 'long', day: 'numeric' });
  if ($('#shDate').textContent !== sd) $('#shDate').textContent = sd;
}

/* ================= weather ================= */
function renderWeather(w) {
  const el = $('#weather');
  if (!w) {
    el.dataset.act = 'wxRetry';
    el.innerHTML = weatherSvg('cloud') + '<div><div class="temp">--°</div><div class="desc soft">Weather shows when you\'re online</div></div>';
    return;
  }
  const [kind, desc] = wxInfo(w.code, w.day);
  el.dataset.act = 'open'; el.dataset.what = 'weather';
  el.innerHTML = weatherSvg(kind) +
    `<div><div class="temp">${w.t}°C</div><div class="desc soft">${desc}</div></div>` +
    `<div class="hl">H: ${w.hi}°C<br>L: ${w.lo}°C</div>` + SVG.chev;
}
async function loadWeather(force) {
  const cached = J(localStorage.wx, null);
  if (cached) renderWeather(cached);
  if (cached && !force && Date.now() - cached.at < 30 * 60e3) return;
  const loc = J(A.location(), null) || { lat: -1.9441, lon: 30.0619 };
  try {
    const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${loc.lat}&longitude=${loc.lon}&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1`);
    const j = await r.json();
    const w = {
      t: Math.round(j.current.temperature_2m), code: j.current.weather_code, day: j.current.is_day,
      hi: Math.round(j.daily.temperature_2m_max[0]), lo: Math.round(j.daily.temperature_2m_min[0]), at: Date.now(),
    };
    localStorage.wx = JSON.stringify(w);
    renderWeather(w);
  } catch (e) {
    if (!cached) renderWeather(null);
  }
}

/* ================= music ================= */
let mediaKey = '';
function renderMusic(force) {
  const m = media;
  const key = [m.access, m.title, m.artist, m.art, m.playing, m.pkg].join('|');
  if (key !== mediaKey || force) {
    mediaKey = key;
    let title, by, art;
    if (!m.access) { title = 'Your music shows here'; by = 'Tap to let SlideOS see what\'s playing'; }
    else if (!m.title) { title = 'Nothing playing'; by = 'Press play to pick up where you left off'; }
    else { title = m.title; by = m.artist || ''; }
    art = m.art ? `<img src="https://slide.icon/art/${m.art}">` : `<div class="note">${SVG.note}</div>`;
    const src = m.pkg ? `<img class="src press" src="${ICON(m.pkg)}" data-pkg="${esc(m.pkg)}">` : '';
    const html = `<div class="row"><div class="art" ${m.pkg ? `data-pkg="${esc(m.pkg)}"` : ''}>${art}</div><div class="meta">` +
      `<div class="top"><div style="min-width:0"><div class="ttl">${esc(title)}</div><div class="by soft">${esc(by)}</div></div>${src}</div>` +
      `<div class="ctrls"><button class="press" data-act="media" data-c="prev">${SVG.prev}</button>` +
      `<button class="pp press" data-act="media" data-c="toggle">${m.playing ? SVG.pause : SVG.play}</button>` +
      `<button class="press" data-act="media" data-c="next">${SVG.next}</button></div></div></div><div class="bar"><i></i></div>`;
    for (const el of [$('#music'), $('#music2')]) {
      el.innerHTML = html;
      el.classList.toggle('idle', !m.title);
      if (!m.access) el.dataset.act = 'open', el.dataset.what = 'media'; else delete el.dataset.act;
    }
  }
  const pct = m.dur > 0 ? Math.min(100, (m.pos || 0) / m.dur * 100) : 0;
  document.querySelectorAll('.music .bar i').forEach(i => { i.style.width = pct + '%'; });
}
function pollMedia() {
  media = J(A.media(), {}) || {};
  renderMusic();
}

/* ================= today ================= */
function fmtTime(ms, ampm) {
  const d = new Date(ms);
  let h = d.getHours(); const m = String(d.getMinutes()).padStart(2, '0');
  if (is24) return String(h).padStart(2, '0') + ':' + m;
  const s = h >= 12 ? ' pm' : ' am'; h = h % 12 || 12;
  return h + ':' + m + (ampm ? s : '');
}
function renderToday() {
  const d = new Date();
  const tile = `<div class="daytile"><div class="m">${d.toLocaleDateString('en-US', { month: 'short' })}</div><div class="d">${d.getDate()}</div><div class="w">${d.toLocaleDateString('en-US', { weekday: 'short' })}</div></div>`;
  let evs = J(A.events(), null);
  if (evs) {
    const now = Date.now();
    // Hide what's already over; keep all-day items, then upcoming by start time.
    evs = evs.filter(e => e.allDay || e.end > now)
      .sort((a, b) => (b.allDay - a.allDay) || (a.begin - b.begin));
  }
  let body;
  if (evs === null) {
    body = `<div class="empty">See today's plans right here.<br><b data-act="calPerm" style="text-decoration:underline">Tap to show my calendar</b></div>`;
  } else if (!evs.length) {
    body = `<div class="empty soft">Nothing planned today.<br>Tap + to add something.</div>`;
  } else {
    const list = evs.slice(0, 3).map(e => {
      const c = '#' + ((e.color >>> 0) & 0xffffff).toString(16).padStart(6, '0');
      const tm = e.allDay ? 'All day' : fmtTime(e.begin) + ' – ' + fmtTime(e.end, true);
      return `<div class="ev press" data-act="event" data-id="${e.id}"><span class="dot" style="background:${c};box-shadow:0 0 6px ${c}"></span><span class="t">${esc(e.title || 'Busy')}</span><span class="tm">${tm}</span></div>`;
    }).join('');
    body = list + (evs.length > 3 ? `<div class="ev soft" style="font-size:12px">+${evs.length - 3} more</div>` : '');
  }
  const el = $('#today');
  el.dataset.act = 'open'; el.dataset.what = 'calendar';
  el.innerHTML = tile + `<div class="agenda"><div class="head"><b>Today</b><button class="plus press" data-act="open" data-what="newEvent" aria-label="Add event">${SVG.plus}</button></div>${body}</div>`;
}

/* ================= dock ================= */
function renderDock() {
  dockMap = J(A.dock(), {}) || {};
  const find = re => (apps.find(a => re.test(a.label)) || {}).pkg;
  const order = [
    dockMap.phone || find(/^phone$|dialer/i),
    dockMap.sms || find(/messag/i),
    dockMap.browser || find(/chrome|browser/i),
    dockMap.gallery || find(/gallery|photos/i),
    dockMap.camera || find(/camera/i),
  ].filter(Boolean);
  const seen = new Set();
  $('#dock').innerHTML = order.filter(p => !seen.has(p) && seen.add(p))
    .map(p => `<img class="press" src="${ICON(p)}" data-pkg="${esc(p)}">`).join('');
}

/* ================= apps deck ================= */
function appBtn(a) {
  return `<button class="app press" data-pkg="${esc(a.pkg)}" data-cls="${esc(a.cls)}"><img decoding="async" src="${ICON(a.pkg)}"><span>${esc(a.label)}</span></button>`;
}
function loadApps() {
  apps = (J(A.apps(), []) || []).sort((x, y) => x.label.localeCompare(y.label, undefined, { sensitivity: 'base' }));
}
let deckIdx = 2;
function renderDeck() {
  const deck = $('#deck');
  const keep = deck.scrollLeft;
  deck.innerHTML = CATS.map(c => {
    const list = c.id === 'all' ? apps : apps.filter(a => catOf(a) === c.id);
    const grid = list.length ? list.map(appBtn).join('') : '<div class="empty" style="grid-column:1/-1;text-align:center;padding:24px 10px">No apps here yet.<br>Hold any app and choose this group.</div>';
    return `<div class="card" data-cat="${c.id}"><div class="scene">${SCENES[c.id]}<div class="lbl"><h2>${c.name}</h2><p>${c.sub}</p></div></div><div class="grid">${grid}</div></div>`;
  }).join('');
  $('#tabs').innerHTML = CATS.map((c, i) => `<button data-act="tab" data-i="${i}">${c.name}</button>`).join('');
  $('#deckDots').innerHTML = CATS.map(() => '<i></i>').join('');
  if (keep) deck.scrollLeft = keep; else scrollDeckTo(deckIdx, false);
  deckFx();
}
function cardLeft(i) {
  const deck = $('#deck'), card = deck.children[i];
  return card.offsetLeft + card.offsetWidth / 2 - deck.clientWidth / 2;
}
function scrollDeckTo(i, smooth = true) {
  const deck = $('#deck');
  if (!deck.children[i]) return;
  deck.scrollTo({ left: cardLeft(i), behavior: smooth ? 'smooth' : 'auto' });
}
let fxQueued = false;
function deckFx() {
  fxQueued = false;
  const deck = $('#deck');
  const mid = deck.scrollLeft + deck.clientWidth / 2;
  let best = 0, bestD = 1e9;
  [...deck.children].forEach((c, i) => {
    const d = (c.offsetLeft + c.offsetWidth / 2 - mid) / c.offsetWidth;
    const ad = Math.min(Math.abs(d), 1.6);
    if (Math.abs(d) < bestD) { bestD = Math.abs(d); best = i; }
    c.style.transform = `translateX(${-d * 26}px) rotateY(${(-d * 24).toFixed(2)}deg) scale(${(1 - ad * 0.14).toFixed(3)})`;
    c.style.zIndex = String(20 - Math.round(ad * 6));
    c.style.opacity = String(1 - Math.max(0, ad - 0.9) * 0.9);
  });
  if (best !== deckIdx || !$('#tabs .on')) {
    deckIdx = best;
    document.querySelectorAll('#tabs button').forEach((b, i) => b.classList.toggle('on', i === best));
    document.querySelectorAll('#deckDots i').forEach((b, i) => b.classList.toggle('on', i === best));
    // Centre the active tab by scrolling only the tab strip (scrollIntoView would also scroll the page and pager).
    const tabs = $('#tabs'), on = $('#tabs .on');
    if (on) tabs.scrollTo({ left: on.offsetLeft - (tabs.clientWidth - on.offsetWidth) / 2, behavior: 'smooth' });
  }
}

/* ================= control sheet ================= */
function refreshState() {
  ctl = J(A.state(), {}) || {};
  const t = (id, on) => { ['#t-', '#q-'].forEach(p => { const e = $(p + id); if (e) e.classList.toggle('on', !!on); }); };
  t('air', ctl.air); t('wifi', ctl.wifi); t('bt', ctl.bt); t('torch', ctl.torch); t('rot', ctl.rotLock); t('dnd', ctl.dnd);
  let name = 'Offline', sub = 'Tap to connect';
  if (ctl.air) { name = 'Airplane mode'; sub = 'Tap to manage'; }
  else if (ctl.net === 'Wi-Fi') { name = 'Wi-Fi'; sub = ctl.online ? 'Online' : 'Connecting…'; }
  else if (ctl.net && ctl.net !== 'Offline') { name = ctl.carrier || 'Mobile data'; sub = ctl.online ? 'Online' : 'Connecting…'; }
  if (ctl.battery != null) sub += ' · ' + ctl.battery + '%' + (ctl.charging ? ' ⚡' : '');
  $('#netName').textContent = name;
  $('#netTxt').textContent = sub;
  $('#sig').classList.toggle('off', !ctl.online);
  if (!dragging.bright && ctl.bright != null) $('#sBright').style.setProperty('--v', Math.sqrt(Math.min(1, Math.max(0, ctl.bright - 1) / ((ctl.brightMax || 255) - 1))));
  if (!dragging.vol && ctl.volMax) $('#sVol').style.setProperty('--v', ctl.vol / ctl.volMax);
}
const dragging = {};
let askedWrite = false;
function slider(el, name, apply) {
  let last = 0;
  const move = (e, final) => {
    const r = el.getBoundingClientRect();
    const x = (e.touches ? e.touches[0] || e.changedTouches[0] : e).clientX;
    const v = Math.min(1, Math.max(0, (x - r.left - 23) / (r.width - 46)));
    el.style.setProperty('--v', v);
    const now = Date.now();
    if (final || now - last > 70) { last = now; apply(v); }
  };
  el.addEventListener('touchstart', e => { e.stopPropagation(); dragging[name] = true; move(e); }, { passive: true });
  el.addEventListener('touchmove', e => { e.stopPropagation(); move(e); }, { passive: true });
  el.addEventListener('touchend', e => { e.stopPropagation(); move(e, true); setTimeout(() => { dragging[name] = false; }, 400); });
}

function ago(ms) {
  const m = Math.round((Date.now() - ms) / 60000);
  if (m < 1) return 'Just now';
  if (m < 60) return m + ' min ago';
  const h = Math.round(m / 60);
  if (h < 24) return h + (h === 1 ? ' hour ago' : ' hours ago');
  return Math.round(h / 24) + ' days ago';
}
const BLOBS = ['#b9a6ff', '#8fd3ff', '#ffb3d9', '#ffd59a', '#9ff0c8', '#c8b6ff'];
function renderRecents() {
  const r = J(A.recents(), []);
  const fan = $('#fan');
  if (r === null) {
    fan.innerHTML = `<div class="handle"></div><div class="none"><div>See your recent apps here.<br><button class="btn press" style="margin-top:10px" data-act="open" data-what="usage">Allow</button></div></div>`;
    $('#mtList').innerHTML = `<div class="empty" style="grid-column:1/-1;text-align:center;padding:30px">Allow SlideOS to see recent apps, then they show up here.<br><br><button class="btn press" data-act="open" data-what="usage">Allow</button></div>`;
    return;
  }
  if (!r.length) {
    fan.innerHTML = `<div class="handle"></div><div class="none soft">Apps you open will show up here.</div>`;
    $('#mtList').innerHTML = `<div class="empty" style="grid-column:1/-1;text-align:center;padding:30px">Apps you open will show up here.</div>`;
    return;
  }
  const five = r.slice(0, 5);
  const mid = (five.length - 1) / 2;
  fan.innerHTML = '<div class="handle"></div><div class="cards">' + five.map((a, i) => {
    const k = i - mid;
    return `<div class="fc press" data-pkg="${esc(a.pkg)}" style="transform:translateX(${k * 50}px) rotate(${k * 8}deg) translateY(${Math.abs(k) * 6}px);z-index:${10 - Math.abs(Math.round(k))}"><img src="${ICON(a.pkg)}"><span>${esc(a.label)}</span></div>`;
  }).join('') + '</div>';
  $('#mtList').innerHTML = r.map((a, i) =>
    `<div class="mt press" data-pkg="${esc(a.pkg)}"><span class="blob" style="background:${BLOBS[i % BLOBS.length]}"></span><img src="${ICON(a.pkg)}"><b>${esc(a.label)}</b><small>${ago(a.last)}</small></div>`).join('');
}

const sheet = $('#sheet');
function H() { return window.innerHeight; }
function sheetDrag(y) {
  sheet.style.transition = 'none';
  sheet.classList.add('show');
  sheet.style.transform = `translateY(${Math.max(0, y)}px)`;
}
function setSheet(open) {
  sheet.style.transition = '';
  sheet.style.transform = '';
  sheet.classList.add('show');
  void sheet.offsetWidth;
  sheet.classList.toggle('open', open);
  if (open) {
    refreshState(); renderRecents(); pollMedia();
    localStorage.hint = 99; const h = $('.hint'); if (h) h.remove();
  } else {
    $('#askIn').blur();
    setTimeout(() => { if (!sheet.classList.contains('open')) sheet.classList.remove('show'); }, 450);
  }
}
const sheetOpen = () => sheet.classList.contains('open');
let paneIdx = 0;
function paneX(px, animate) {
  document.querySelectorAll('.pane').forEach(p => { p.style.transition = animate ? '' : 'none'; p.style.transform = `translateX(${px}px)`; });
}
function showPane(i, smooth = true) {
  paneIdx = Math.max(0, Math.min(1, i));
  paneX(-paneIdx * $('#panes').clientWidth, smooth);
  document.querySelectorAll('.sheet-tabs [data-act=pane]').forEach((b, k) => b.classList.toggle('on', k === paneIdx));
  if (paneIdx === 1) renderRecents();
}

/* ================= notification shade ================= */
const shade = $('#shade');
const shadeOpen = () => shade.classList.contains('open');
let notifs = [], shadeBusy = false, shadeDirty = false, nTimer = 0;
function shadeDrag(y) {
  shade.style.transition = 'none';
  shade.classList.add('show');
  shade.style.transform = `translateY(${Math.min(0, y)}px)`;
}
function setShade(open) {
  shade.style.transition = '';
  shade.style.transform = '';
  shade.classList.add('show');
  void shade.offsetWidth;
  shade.classList.toggle('open', open);
  if (open) { renderClock(); refreshState(); renderShade(); $('#nList').scrollTop = 0; }
  else {
    const i = document.activeElement; if (i && i.blur) i.blur();
    setTimeout(() => { if (!shadeOpen()) shade.classList.remove('show'); }, 450);
  }
}
function shortAgo(ms) {
  const m = Math.floor((Date.now() - ms) / 60000);
  if (m < 1) return 'now';
  if (m < 60) return m + 'm';
  if (m < 24 * 60) return Math.floor(m / 60) + 'h';
  return new Date(ms).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}
const BELL = '<svg class="ic" viewBox="0 0 24 24"><path d="M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z"/><path d="M10 20.5a2 2 0 0 0 4 0"/></svg>';
const SEND = '<svg class="ic" viewBox="0 0 24 24"><path d="M4 12 20 4l-6 16-3-7z"/></svg>';
function renderShade() {
  if (shadeBusy) { shadeDirty = true; return; }
  shadeDirty = false;
  const r = J(A.notifs ? A.notifs() : '[]', []);
  const list = $('#nList');
  if (r === null) {
    notifs = [];
    $('#shClear').hidden = true;
    list.innerHTML = `<div class="sh-empty">${BELL}See your notifications here, in the SlideOS style.<br><button class="btn press" data-act="open" data-what="media">Allow</button></div>`;
    return;
  }
  notifs = r;
  $('#shClear').hidden = !r.some(n => n.clear);
  if (!r.length) {
    list.innerHTML = `<div class="sh-empty">${BELL}You're all caught up.<br>New notifications will show up here.</div>`;
    return;
  }
  list.innerHTML = r.map(n => {
    const pic = n.pic ? `<img class="nc-pic" src="https://slide.icon/pic/${encodeURIComponent(n.key)}?t=${n.time}" onerror="this.remove()">` : '';
    const acts = n.acts && n.acts.length ? `<div class="nc-acts">${n.acts.map(a => `<button class="press" data-act="nAct" data-i="${a.i}" data-reply="${a.reply ? 1 : ''}">${esc(a.t)}</button>`).join('')}</div>` : '';
    return `<div class="nc" data-act="nOpen" data-key="${esc(n.key)}">` +
      `<div class="nc-hd"><img src="${ICON(n.pkg)}"><span class="app">${esc(n.app)}</span>${n.sub ? `<span>· ${esc(n.sub)}</span>` : ''}<span>· ${shortAgo(n.time)}</span></div>` +
      `<div class="nc-body"><div class="nc-tx">${n.title ? `<b>${esc(n.title)}</b>` : ''}${n.text ? `<p>${esc(n.text)}</p>` : ''}</div>${pic}</div>` +
      acts + `</div>`;
  }).join('');
}
function onNotifs() {
  clearTimeout(nTimer);
  nTimer = setTimeout(() => { if (shadeOpen()) renderShade(); }, 150);
}
function dismissCard(card, dir) {
  const n = notifs.find(x => x.key === card.dataset.key);
  card.style.transition = '';
  if (!n || !n.clear) {
    card.style.transform = ''; card.style.opacity = '';
    A.toast('This one stays until the app is done with it');
    return;
  }
  card.style.transform = `translateX(${dir * innerWidth}px)`;
  card.style.opacity = '0';
  haptic();
  setTimeout(() => {
    card.classList.add('gone');
    A.notifDismiss(n.key);
    notifs = notifs.filter(x => x !== n);
    $('#shClear').hidden = !notifs.some(x => x.clear);
    setTimeout(() => { card.remove(); if (!notifs.length) renderShade(); }, 320);
  }, 220);
}
function clearAllNotifs() {
  const cards = [...document.querySelectorAll('#nList .nc')].filter(c => (notifs.find(x => x.key === c.dataset.key) || {}).clear);
  cards.forEach((c, i) => setTimeout(() => { c.style.transform = `translateX(${innerWidth}px)`; c.style.opacity = '0'; }, i * 45));
  haptic();
  setTimeout(() => { A.notifClearAll(); renderShade(); }, cards.length * 45 + 320);
}
function openReply(card, i) {
  let f = card.querySelector('.nc-reply');
  if (!f) {
    f = document.createElement('form');
    f.className = 'nc-reply';
    f.innerHTML = `<input placeholder="Write a reply" enterkeyhint="send" autocomplete="off"><button type="submit" class="press" aria-label="Send">${SEND}</button>`;
    f.addEventListener('submit', e => {
      e.preventDefault();
      const text = f.querySelector('input').value.trim();
      if (!text) return;
      const ok = A.notifAction(card.dataset.key, +f.dataset.i, text);
      A.toast(ok ? 'Reply sent' : "Couldn't send that. Open the app to reply.");
      if (ok) { f.remove(); shadeBusy = false; if (shadeDirty) setTimeout(renderShade, 600); }
    });
    card.appendChild(f);
  }
  f.dataset.i = i;
  shadeBusy = true;
  const input = f.querySelector('input');
  input.focus();
  input.addEventListener('blur', () => setTimeout(() => { if (!card.contains(document.activeElement)) { shadeBusy = false; if (shadeDirty) renderShade(); } }, 200), { once: true });
}

/* ================= search ================= */
function openSearch() {
  $('#search').classList.add('open');
  $('#q').value = '';
  renderResults('');
  setTimeout(() => $('#q').focus(), 50);
}
function closeSearch() { $('#q').blur(); $('#search').classList.remove('open'); }
function matches(q) {
  q = q.trim().toLowerCase();
  if (!q) return apps;
  const starts = [], has = [];
  for (const a of apps) {
    const l = a.label.toLowerCase();
    if (l.startsWith(q) || l.split(/\s+/).some(w => w.startsWith(q))) starts.push(a);
    else if (l.includes(q)) has.push(a);
  }
  return starts.concat(has);
}
function renderResults(q) {
  const list = matches(q);
  let html = list.map(appBtn).join('');
  if (q.trim()) html += `<button class="webask press" data-act="web" data-q="${esc(q.trim())}">${SVG.web}<span>Search the web for “${esc(q.trim())}”</span></button>`;
  $('#results').innerHTML = html;
}

/* ================= app menu ================= */
let menuApp = null;
function openMenu(pkg) {
  const a = apps.find(x => x.pkg === pkg) || { pkg, label: pkg, cls: '', sys: true };
  menuApp = a;
  const cur = catOf(a);
  $('#menu').innerHTML =
    `<div class="who"><img src="${ICON(a.pkg)}"><b>${esc(a.label)}</b></div>` +
    `<div class="lbl">Show in</div><div class="cats">` +
    CATS.slice(1).map(c => `<button class="press ${c.id === cur ? 'on' : ''}" data-act="setCat" data-cat="${c.id}">${c.name}</button>`).join('') + `</div>` +
    `<div class="acts"><button data-act="mOpen">${SVG.open}Open</button><button data-act="mInfo">${SVG.info}App info</button>` +
    (a.sys ? '' : `<button class="danger" data-act="mUninstall">${SVG.trash}Uninstall</button>`) + `</div>`;
  $('#scrim').classList.add('open');
  $('#menu').classList.add('open');
  haptic();
}
function closeMenu() { $('#scrim').classList.remove('open'); $('#menu').classList.remove('open'); }

/* ================= taps ================= */
let suppressClick = false;
function launch(pkg, cls) {
  haptic();
  if (!A.launch(pkg, cls || '')) A.toast('That app could not open. Try again from Settings > Apps.');
}
document.addEventListener('click', e => {
  if (suppressClick) { suppressClick = false; e.preventDefault(); e.stopPropagation(); return; }
  const el = e.target.closest('[data-act],[data-pkg]');
  if (!el) return;
  const act = el.dataset.act;
  if (!act && el.dataset.pkg) return launch(el.dataset.pkg, el.dataset.cls);
  switch (act) {
    case 'tab': scrollDeckTo(+el.dataset.i); haptic(); break;
    case 'allapps': scrollDeckTo(0); break;
    case 'search': openSearch(); break;
    case 'closeSearch': closeSearch(); break;
    case 'web': A.ask(el.dataset.q); closeSearch(); break;
    case 'open': haptic(); A.open(el.dataset.what); break;
    case 'wxRetry': loadWeather(true); break;
    case 'calPerm': e.stopPropagation(); A.requestCalendar(); break;
    case 'event': A.openEvent(+el.dataset.id); break;
    case 'media': {
      haptic();
      const c = el.dataset.c === 'toggle' ? (media.playing ? 'pause' : 'play') : el.dataset.c;
      A.mediaCmd(c);
      if (c === 'play' || c === 'pause') { media.playing = c === 'play'; renderMusic(true); }
      setTimeout(pollMedia, 350); setTimeout(pollMedia, 1200);
      break;
    }
    case 'tog': {
      haptic();
      ctl = J(A.toggle(el.dataset.what), ctl);
      el.classList.toggle('on');
      setTimeout(refreshState, 700); setTimeout(refreshState, 2000);
      break;
    }
    case 'pane': showPane(+el.dataset.i); break;
    case 'nOpen': {
      if (e.target.closest('.nc-reply')) return;
      haptic();
      if (A.notifOpen(el.dataset.key)) setTimeout(() => setShade(false), 250);
      else { A.toast('That notification is gone'); renderShade(); }
      break;
    }
    case 'nAct': {
      const card = el.closest('.nc');
      if (el.dataset.reply) { openReply(card, +el.dataset.i); break; }
      haptic();
      if (A.notifAction(card.dataset.key, +el.dataset.i, null)) setTimeout(renderShade, 500);
      else A.toast('That button no longer works');
      break;
    }
    case 'nClear': clearAllNotifs(); break;
    case 'chip': { const i = $('#askIn'); i.value = el.dataset.q; i.focus(); i.setSelectionRange(i.value.length, i.value.length); break; }
    case 'closeMenu': closeMenu(); break;
    case 'setCat': {
      overrides[menuApp.pkg] = el.dataset.cat;
      localStorage.cats = JSON.stringify(overrides);
      closeMenu(); renderDeck();
      A.toast(menuApp.label + ' moved to ' + CATS.find(c => c.id === el.dataset.cat).name);
      break;
    }
    case 'mOpen': closeMenu(); launch(menuApp.pkg, menuApp.cls); break;
    case 'mInfo': closeMenu(); A.appInfo(menuApp.pkg); break;
    case 'mUninstall': closeMenu(); A.uninstall(menuApp.pkg); break;
  }
}, true);

/* long press on any app icon */
let lp = null;
document.addEventListener('touchstart', e => {
  const el = e.target.closest('[data-pkg]');
  if (!el || e.touches.length > 1) return;
  const t = e.touches[0];
  lp = { x: t.clientX, y: t.clientY, timer: setTimeout(() => { suppressClick = true; lp = null; openMenu(el.dataset.pkg); setTimeout(() => { suppressClick = false; }, 800); }, 480) };
}, { passive: true });
document.addEventListener('touchmove', e => {
  if (!lp) return;
  const t = e.touches[0];
  if (Math.abs(t.clientX - lp.x) > 10 || Math.abs(t.clientY - lp.y) > 10) { clearTimeout(lp.timer); lp = null; }
}, { passive: true });
document.addEventListener('touchend', () => { if (lp) { clearTimeout(lp.timer); lp = null; } }, { passive: true });
document.addEventListener('contextmenu', e => e.preventDefault());

/* ================= gestures ================= */
// Follow one finger by id, so a resting palm or a second touch never blocks a swipe.
function pick(list, id) { for (const t of list) if (t.identifier === id) return t; return null; }
// Pager between Home (0) and Apps (1), driven by our own touch code so every swipe lands.
let pageIdx = 0;
const pagerEl = $('#pager');
function setPage(i, animate = true) {
  pageIdx = i;
  pagerEl.style.transition = animate ? '' : 'none';
  pagerEl.style.transform = `translateX(${-i * window.innerWidth}px)`;
  document.querySelectorAll('#homeDots i').forEach((d, k) => d.classList.toggle('on', k === i));
}
function pagerDrag(dx) {
  pagerEl.style.transition = 'none';
  const x = Math.min(0, Math.max(-window.innerWidth, -pageIdx * window.innerWidth + dx));
  pagerEl.style.transform = `translateX(${x}px)`;
}
function pagerRelease(dx, ms) {
  const v = dx / Math.max(1, ms);
  let i = pageIdx;
  if (dx < -window.innerWidth * 0.22 || v < -0.3) i = 1;
  else if (dx > window.innerWidth * 0.22 || v > 0.3) i = 0;
  setPage(i);
}
// Apps page: drag the pager back to Home when the swipe starts outside the card deck,
// or when the deck is already at its first card and the swipe goes right.
(function appsGestures() {
  const page = $('#apps'), deck = $('#deck');
  let g = null;
  page.addEventListener('touchstart', e => {
    if (g) return;
    const t = e.changedTouches[0];
    g = { id: t.identifier, x: t.clientX, y: t.clientY, t: Date.now(), mode: null, dx: 0, inDeck: !!e.target.closest('#deck'), atStart: deck.scrollLeft <= 4 };
  }, { passive: true });
  page.addEventListener('touchmove', e => {
    if (!g) return;
    const t = pick(e.touches, g.id); if (!t) return;
    const dx = t.clientX - g.x, dy = t.clientY - g.y;
    if (!g.mode) {
      if (Math.abs(dx) > 14 && Math.abs(dx) > Math.abs(dy) * 1.2) g.mode = (!g.inDeck || (g.atStart && dx > 0)) ? 'page' : 'other';
      else if (Math.abs(dy) > 14) g.mode = 'other';
    }
    if (g.mode === 'page') { g.dx = dx; pagerDrag(dx); }
  }, { passive: true });
  const end = e => {
    if (!g || !pick(e.changedTouches, g.id)) return;
    if (g.mode === 'page') pagerRelease(g.dx, Date.now() - g.t);
    g = null;
  };
  page.addEventListener('touchend', end);
  page.addEventListener('touchcancel', end);
})();

// Home: slide sideways = Apps, slide up = controls, slide down = notifications.
(function homeGestures() {
  const home = $('#home');
  let g = null;
  home.addEventListener('touchstart', e => {
    if (g) return;
    const t = e.changedTouches[0];
    g = { id: t.identifier, x: t.clientX, y: t.clientY, t: Date.now(), mode: null, dy: 0, dx: 0 };
  }, { passive: true });
  home.addEventListener('touchmove', e => {
    if (!g) return;
    const t = pick(e.touches, g.id); if (!t) return;
    const dx = t.clientX - g.x, dy = t.clientY - g.y;
    if (!g.mode) {
      if (Math.abs(dy) > 14 && Math.abs(dy) > Math.abs(dx) * 1.3) g.mode = dy < 0 ? 'up' : 'down';
      else if (Math.abs(dx) > 14) g.mode = 'x';
    }
    g.dy = dy; g.dx = dx;
    if (g.mode === 'up') { if (lp) { clearTimeout(lp.timer); lp = null; } sheetDrag(H() + dy); }
    if (g.mode === 'down') { if (lp) { clearTimeout(lp.timer); lp = null; } shadeDrag(-H() + dy); }
    if (g.mode === 'x') pagerDrag(dx);
  }, { passive: true });
  const homeEnd = e => {
    if (!g || !pick(e.changedTouches, g.id)) return;
    const v = g.dy / Math.max(1, Date.now() - g.t);
    if (g.mode === 'x') pagerRelease(g.dx, Date.now() - g.t);
    else if (g.mode === 'up') setSheet(g.dy < -H() * 0.16 || v < -0.45);
    else if (g.mode === 'down') setShade(g.dy > H() * 0.16 || v > 0.45);
    g = null;
  };
  home.addEventListener('touchend', homeEnd);
  home.addEventListener('touchcancel', homeEnd);
})();

// Sheet: pull down from the top (or when scrolled to top) to close.
(function sheetGestures() {
  let g = null;
  sheet.addEventListener('touchstart', e => {
    if (g) return;
    const t = e.changedTouches[0];
    const pane = [...document.querySelectorAll('.pane')].find(p => Math.abs(p.getBoundingClientRect().left) < 5);
    g = { id: t.identifier, y: t.clientY, x: t.clientX, t: Date.now(), mode: null, dy: 0, dx: 0, side: !e.target.closest('.chips, input, .slider'), ok: !!e.target.closest('#sheetTop') || !pane || pane.scrollTop <= 0 };
  }, { passive: true });
  sheet.addEventListener('touchmove', e => {
    if (!g) return;
    const t = pick(e.touches, g.id); if (!t) return;
    const dy = t.clientY - g.y, dx = t.clientX - g.x;
    if (!g.mode) {
      if (g.ok && dy > 12 && dy > Math.abs(dx) * 1.3) g.mode = 'close';
      else if (g.side && Math.abs(dx) > 12 && Math.abs(dx) > Math.abs(dy) * 1.2) g.mode = 'pane';
      else if (Math.abs(dy) > 12 || Math.abs(dx) > 12) g.mode = 'other';
    }
    if (g.mode === 'close') { e.preventDefault(); g.dy = dy; sheetDrag(dy); }
    if (g.mode === 'pane') {
      e.preventDefault(); g.dx = dx;
      const W = $('#panes').clientWidth;
      let x = -paneIdx * W + dx;
      if (x > 0) x *= 0.3; else if (x < -W) x = -W + (x + W) * 0.3;
      paneX(x, false);
    }
  }, { passive: false });
  const sheetEnd = e => {
    if (!g || !pick(e.changedTouches, g.id)) return;
    if (g.mode === 'close') {
      const v = g.dy / Math.max(1, Date.now() - g.t);
      setSheet(!(g.dy > H() * 0.16 || v > 0.45));
    }
    if (g.mode === 'pane') {
      const W = $('#panes').clientWidth, v = g.dx / Math.max(1, Date.now() - g.t);
      const i = g.dx < -W * 0.2 || v < -0.3 ? paneIdx + 1 : g.dx > W * 0.2 || v > 0.3 ? paneIdx - 1 : paneIdx;
      if (i !== paneIdx && i >= 0 && i <= 1) haptic();
      showPane(i);
      suppressClick = true; setTimeout(() => { suppressClick = false; }, 300);
    }
    g = null;
  };
  sheet.addEventListener('touchend', sheetEnd);
  sheet.addEventListener('touchcancel', sheetEnd);
})();

// Shade: swipe a card sideways to dismiss it; swipe up to close.
(function shadeGestures() {
  let g = null;
  shade.addEventListener('touchstart', e => {
    if (g) return;
    const t = e.changedTouches[0];
    const list = $('#nList');
    const atEnd = list.scrollTop + list.clientHeight >= list.scrollHeight - 2;
    g = { id: t.identifier, x: t.clientX, y: t.clientY, t: Date.now(), mode: null, dx: 0, dy: 0,
      card: e.target.closest('input') ? null : e.target.closest('.nc'),
      closeOk: !!e.target.closest('#shadeTop, .sh-head, .sh-foot') || atEnd || !list.contains(e.target) };
  }, { passive: true });
  shade.addEventListener('touchmove', e => {
    if (!g) return;
    const t = pick(e.touches, g.id); if (!t) return;
    const dx = t.clientX - g.x, dy = t.clientY - g.y;
    if (!g.mode) {
      if (g.card && Math.abs(dx) > 12 && Math.abs(dx) > Math.abs(dy) * 1.2) { g.mode = 'card'; shadeBusy = true; }
      else if (g.closeOk && dy < -12 && -dy > Math.abs(dx) * 1.2) g.mode = 'close';
      else if (Math.abs(dx) > 12 || Math.abs(dy) > 12) g.mode = 'other';
    }
    g.dx = dx; g.dy = dy;
    if (g.mode === 'card') {
      e.preventDefault();
      g.card.style.transition = 'none';
      g.card.style.transform = `translateX(${dx}px)`;
      g.card.style.opacity = String(Math.max(0.25, 1 - Math.abs(dx) / innerWidth));
    }
    if (g.mode === 'close') { e.preventDefault(); shadeDrag(dy); }
  }, { passive: false });
  const shadeEnd = e => {
    if (!g || !pick(e.changedTouches, g.id)) return;
    const ms = Math.max(1, Date.now() - g.t);
    if (g.mode === 'card') {
      const v = g.dx / ms;
      if (Math.abs(g.dx) > innerWidth * 0.33 || Math.abs(v) > 0.5) dismissCard(g.card, g.dx > 0 ? 1 : -1);
      else { g.card.style.transition = ''; g.card.style.transform = ''; g.card.style.opacity = ''; }
      shadeBusy = false;
      suppressClick = true; setTimeout(() => { suppressClick = false; }, 300);
      if (shadeDirty) setTimeout(renderShade, 700);
    }
    if (g.mode === 'close') setShade(!(g.dy < -H() * 0.16 || g.dy / ms < -0.45));
    if (!g.mode && !e.target.closest('.nc, button, input') && e.type === 'touchend') setShade(false);
    g = null;
  };
  shade.addEventListener('touchend', shadeEnd);
  shade.addEventListener('touchcancel', shadeEnd);
})();

/* ================= wiring ================= */
$('#deck').addEventListener('scroll', () => { if (!fxQueued) { fxQueued = true; requestAnimationFrame(deckFx); } }, { passive: true });
$('#fan').addEventListener('click', e => { if (!e.target.closest('[data-pkg],[data-act]')) showPane(1); });
$('#askForm').addEventListener('submit', e => {
  e.preventDefault();
  const q = $('#askIn').value.trim();
  if (!q) return;
  $('#askIn').blur();
  A.ask(q);
  $('#askIn').value = '';
});
$('#searchForm').addEventListener('submit', e => {
  e.preventDefault();
  const q = $('#q').value;
  const first = matches(q)[0];
  if (first && q.trim()) launch(first.pkg, first.cls); else if (q.trim()) A.ask(q.trim());
  closeSearch();
});
$('#q').addEventListener('input', e => renderResults(e.target.value));
slider($('#sBright'), 'bright', v => {
  if (!ctl.canWrite) { if (!askedWrite) { askedWrite = true; A.toast('Allow SlideOS to change brightness, then come back'); A.setBrightness(128); } return; }
  A.setBrightness(Math.round(1 + ((ctl.brightMax || 255) - 1) * v * v));
});
slider($('#sVol'), 'vol', v => { if (ctl.volMax) A.setVolume(Math.round(v * ctl.volMax)); });

function onBack() {
  if ($('#menu').classList.contains('open')) return closeMenu();
  if ($('#search').classList.contains('open')) return closeSearch();
  if (shadeOpen()) return setShade(false);
  if (sheetOpen()) return setSheet(false);
  goHome();
}
function goHome() {
  closeMenu(); closeSearch();
  if (sheetOpen()) setSheet(false);
  if (shadeOpen()) setShade(false);
  if (pageIdx !== 0) setPage(0);
}
function onAppsChanged() { loadApps(); renderDeck(); renderDock(); }
function refreshAll() { renderToday(); loadWeather(); pollMedia(); if (sheetOpen()) { refreshState(); renderRecents(); } if (shadeOpen()) { refreshState(); renderShade(); } }
let timers = [];
function startTimers() {
  stopTimers();
  timers.push(setInterval(renderClock, 1000));
  timers.push(setInterval(pollMedia, 1000));
  timers.push(setInterval(() => { if (sheetOpen() || shadeOpen()) refreshState(); }, 2000));
  timers.push(setInterval(() => { if (shadeOpen() && !shadeBusy) renderShade(); }, 60e3));
  timers.push(setInterval(renderToday, 5 * 60e3));
  timers.push(setInterval(() => loadWeather(), 10 * 60e3));
}
function stopTimers() { timers.forEach(clearInterval); timers = []; }
function onResumeApp() { resumed = true; is24 = !!A.is24(); renderClock(); refreshAll(); startTimers(); }
function onPauseApp() { resumed = false; stopTimers(); }

function showHint() {
  const n = +(localStorage.hint || 0);
  if (n >= 3) return;
  localStorage.hint = n + 1;
  const h = document.createElement('div');
  h.className = 'hint glass';
  h.innerHTML = SVG.up + 'Slide up for controls & assistant';
  $('#home').appendChild(h);
  setTimeout(() => h.remove(), 7000);
}

function init() {
  is24 = !!A.is24();
  loadApps();
  renderClock();
  renderDock();
  renderDeck();
  renderToday();
  pollMedia();
  loadWeather();
  startTimers();
  showHint();
  requestAnimationFrame(() => scrollDeckTo(deckIdx, false));
  if (MOCK) {
    setInsets(28, 16, 0);
    if (location.hash === '#apps') setTimeout(() => { setPage(1, false); scrollDeckTo(deckIdx, false); }, 50);
    if (location.hash === '#sheet') setTimeout(() => setSheet(true), 50);
    if (location.hash === '#shade') setTimeout(() => setShade(true), 50);
    if (location.hash === '#multi') setTimeout(() => { setSheet(true); showPane(1, false); }, 50);
  }
}
init();

/* ================= desktop preview stand-in ================= */
function mockIcon(p) {
  const colors = ['#34c759', '#0a84ff', '#ff9f0a', '#ff375f', '#bf5af2', '#64d2ff', '#ffd60a', '#30d158'];
  let h = 0; for (const ch of p) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  const c = colors[h % colors.length];
  const letter = (p.split('.').pop()[0] || '?').toUpperCase();
  return 'data:image/svg+xml,' + encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48"><defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".35"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient></defs><rect width="48" height="48" rx="13" fill="${c}"/><rect width="48" height="48" rx="13" fill="url(#g)"/><text x="24" y="31" font-family="sans-serif" font-size="20" font-weight="600" fill="#fff" text-anchor="middle">${letter}</text></svg>`);
}
function mockBridge() {
  const names = ['Phone', 'Messages', 'Chrome', 'Gallery', 'Camera', 'Gmail', 'Calendar', 'Drive', 'Docs', 'Notes', 'Music', 'YouTube', 'Boomplay', 'CapCut', 'WhatsApp', 'Maps', 'MoMo', 'Weather', 'Health', 'Jumia Food', 'Settings', 'Calculator', 'Clock', 'File Manager', 'Play Store', 'Phone Master', 'Instagram', 'Teams'];
  const list = names.map(n => ({ pkg: 'app.' + n.toLowerCase().replace(/\s+/g, ''), cls: 'Main', label: n, cat: -1, sys: false }));
  const now = new Date(); const at = (h, m) => new Date(now.getFullYear(), now.getMonth(), now.getDate(), h, m).getTime();
  return {
    apps: () => JSON.stringify(list),
    dock: () => JSON.stringify({ phone: 'app.phone', sms: 'app.messages', browser: 'app.chrome', gallery: 'app.gallery', camera: 'app.camera' }),
    is24: () => true,
    location: () => 'null',
    media: () => JSON.stringify({ access: true, pkg: 'app.boomplay', title: 'Silent Orbit', artist: 'Luna Waves', playing: true, pos: 74000, dur: 200000 }),
    events: () => JSON.stringify([
      { id: 1, title: 'Design Sync', begin: at(10, 0), end: at(11, 0), color: 0xffe879f9 | 0 },
      { id: 2, title: 'Project Review', begin: at(14, 0), end: at(15, 0), color: 0xfffbbf24 | 0 },
      { id: 3, title: 'Workout', begin: at(18, 30), end: at(19, 30), color: 0xff34d399 | 0 }]),
    state: () => JSON.stringify({ wifi: true, bt: false, air: false, dnd: false, torch: false, rotLock: false, bright: 160, vol: 6, volMax: 15, canWrite: true, net: 'Mobile data', online: true, carrier: 'MTN Rwanda', battery: 64, charging: false }),
    recents: () => JSON.stringify(['Chrome', 'Gallery', 'Notes', 'Maps', 'WhatsApp', 'Music'].map((n, i) => ({ pkg: 'app.' + n.toLowerCase(), label: n, last: Date.now() - (i + 1) * 9 * 60000 }))),
    toggle: () => '{}', launch: () => true, open: () => true, ask: () => true, toast: m => console.log(m), haptic: () => { },
    notifications: () => { }, mediaCmd: () => { }, setBrightness: () => true, setVolume: () => { }, appInfo: () => { },
    uninstall: () => { }, openEvent: () => { }, requestCalendar: () => { },
    notifs: () => JSON.stringify([
      { key: 'a', pkg: 'app.whatsapp', app: 'WhatsApp', title: 'Aline', text: 'Are we still meeting at 4? I can bring the slides.', time: Date.now() - 2 * 60000, clear: true, pic: false, acts: [{ i: 0, t: 'Reply', reply: true }, { i: 1, t: 'Mark as read' }] },
      { key: 'b', pkg: 'app.gmail', app: 'Gmail', sub: 'you@example.com', title: 'Your order has shipped', text: 'Track your package: it should arrive on Friday.', time: Date.now() - 38 * 60000, clear: true, pic: false, acts: [{ i: 0, t: 'Archive' }] },
      { key: 'c', pkg: 'app.calendar', app: 'Calendar', title: 'Design Sync', text: '10:00 – 11:00', time: Date.now() - 3 * 3600e3, clear: true, pic: false, acts: [] },
      { key: 'd', pkg: 'app.usb', app: 'Android System', title: 'USB file transfer turned on', text: 'Tap for more options.', time: Date.now() - 5 * 3600e3, clear: false, pic: false, acts: [] }]),
    notifOpen: () => true, notifDismiss: () => { }, notifClearAll: () => { }, notifAction: () => true,
  };
}
window.addEventListener('resize', () => showPane(paneIdx, false));

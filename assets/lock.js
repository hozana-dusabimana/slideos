'use strict';
/* SlideOS lock screen. Swipe up hands over to the phone's own unlock (face, fingerprint, PIN). */
const $ = s => document.querySelector(s);
const J = (s, d) => { try { return JSON.parse(s); } catch (e) { return d; } };
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const MOCK = !window.SlideLock;
const L = window.SlideLock || {
  notifs: () => JSON.stringify([
    { key: 'm', pkg: 'app.music', app: 'Boomplay', title: 'Silent Orbit', text: 'Luna Waves', time: Date.now() - 60000, media: true, acts: [{ i: 0, t: 'Previous' }, { i: 1, t: 'Pause' }, { i: 2, t: 'Next' }] },
    { key: 'a', pkg: 'app.whatsapp', app: 'WhatsApp', title: 'Aline', text: 'Are we still meeting at 4?', time: Date.now() - 2 * 60000, acts: [] },
    { key: 'b', pkg: 'app.gmail', app: 'Gmail', title: 'Your order has shipped', text: 'It should arrive on Friday.', time: Date.now() - 38 * 60000, acts: [] },
    { key: 'c', pkg: 'app.calendar', app: 'Calendar', title: 'Design Sync', text: '10:00 – 11:00', time: Date.now() - 3 * 3600e3, acts: [] }]),
  is24: () => true, secure: () => true, unlock: () => console.log('unlock'), openNotif: k => console.log('open', k),
  mediaAction: () => true, camera: () => { }, haptic: () => { },
};
const ICON = p => MOCK ? 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40"><rect width="40" height="40" rx="11" fill="#6d5cff"/></svg>') : 'https://slide.icon/app/' + encodeURIComponent(p);
const haptic = () => { try { L.haptic(); } catch (e) { } };

function setInsets(top, bottom) {
  document.documentElement.style.setProperty('--top', top + 'px');
  document.documentElement.style.setProperty('--bottom', bottom + 'px');
}
window.setInsets = setInsets;

/* clock + weather */
let is24 = true;
function renderClock() {
  const d = new Date();
  let h = d.getHours();
  if (!is24) { h = h % 12; if (h === 0) h = 12; }
  const t = (is24 ? String(h).padStart(2, '0') : h) + ':' + String(d.getMinutes()).padStart(2, '0');
  if ($('#clock').textContent !== t) $('#clock').textContent = t;
  const ds = d.toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric' });
  if ($('#date').textContent !== ds) $('#date').textContent = ds;
}
function wxDesc(c) {
  if (c === 0) return 'Clear';
  if (c <= 2) return 'Partly cloudy';
  if (c === 3) return 'Cloudy';
  if (c <= 48) return 'Foggy';
  if (c <= 57) return 'Drizzle';
  if (c <= 67 || (c >= 80 && c <= 82)) return 'Rain';
  if (c <= 77 || c === 85 || c === 86) return 'Snow';
  return 'Storms';
}
function renderWeather() {
  const w = J(localStorage.wx, null);
  $('#wx').innerHTML = w && Date.now() - w.at < 6 * 3600e3
    ? `<b>${w.t}°C</b><span>${wxDesc(w.code)} · H ${w.hi}° L ${w.lo}°</span>` : '';
}

/* notifications */
const MEDIA_ICON = {
  prev: '<svg viewBox="0 0 24 24"><path d="M6 5h2v14H6zM20 5v14L9 12z"/></svg>',
  next: '<svg viewBox="0 0 24 24"><path d="M16 5h2v14h-2zM4 5v14l11-7z"/></svg>',
  play: '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>',
  pause: '<svg viewBox="0 0 24 24"><path d="M7 5h4v14H7zM13 5h4v14h-4z"/></svg>',
};
function mediaIcon(t) {
  t = t.toLowerCase();
  if (/prev|back|rewind/.test(t)) return MEDIA_ICON.prev;
  if (/next|skip|forward/.test(t)) return MEDIA_ICON.next;
  if (/pause/.test(t)) return MEDIA_ICON.pause;
  if (/play/.test(t)) return MEDIA_ICON.play;
  return null;
}
function ago(ms) {
  const m = Math.floor((Date.now() - ms) / 60000);
  if (m < 1) return 'now';
  if (m < 60) return m + 'm';
  if (m < 1440) return Math.floor(m / 60) + 'h';
  return new Date(ms).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}
const MAX = 4;
function renderNotifs() {
  const r = J(L.notifs(), []) || [];
  const media = r.filter(n => n.media).slice(0, 1);
  const rest = r.filter(n => !n.media);
  const shown = rest.slice(0, MAX - media.length);
  const more = rest.length - shown.length;
  const card = n => {
    const pic = n.pic ? `<img class="pic" src="https://slide.icon/pic/${encodeURIComponent(n.key)}?t=${n.time}" onerror="this.remove()">` : '';
    const tx = `<div class="tx"><div class="hd"><b>${esc(n.app)}</b><span>· ${ago(n.time)}</span></div>` +
      (n.title ? `<div class="t">${esc(n.title)}</div>` : '') + (n.text ? `<div class="x">${esc(n.text)}</div>` : '') + `</div>`;
    let mb = '';
    if (n.media && n.acts && n.acts.length) {
      mb = '<div class="mb">' + n.acts.map(a => {
        const ic = mediaIcon(a.t);
        return `<button class="press${ic ? '' : ' txt'}" data-media="${a.i}" aria-label="${esc(a.t)}">${ic || esc(a.t)}</button>`;
      }).join('') + '</div>';
    }
    return `<div class="ln press${n.media ? ' media' : ''}" data-key="${esc(n.key)}"><img src="${ICON(n.pkg)}">${tx}${pic}${mb}</div>`;
  };
  $('#list').innerHTML = media.concat(shown).map(card).join('') +
    (more > 0 ? `<button class="lk-more press" data-more="1">+${more} more · unlock to see all</button>` : '');
}
let nTimer = 0;
window.onNotifs = () => { clearTimeout(nTimer); nTimer = setTimeout(renderNotifs, 150); };

/* unlocking */
const stage = $('#stage');
function unlock() {
  haptic();
  stage.style.transform = `translateY(${-innerHeight * 0.35}px)`;
  stage.style.opacity = '0.2';
  L.unlock();
}
function settle() { stage.classList.remove('drag'); stage.style.transform = ''; stage.style.opacity = ''; }
window.onUnlockCancelled = settle;
window.onShow = () => { settle(); is24 = !!L.is24(); renderClock(); renderWeather(); renderNotifs(); };

let suppress = false;
document.addEventListener('click', e => {
  if (suppress) { suppress = false; return; }
  const m = e.target.closest('[data-media]');
  if (m) { haptic(); L.mediaAction(m.closest('.ln').dataset.key, +m.dataset.media); setTimeout(renderNotifs, 600); return; }
  if (e.target.closest('[data-more]')) return unlock();
  const n = e.target.closest('.ln');
  if (n) { haptic(); stage.style.opacity = '0.4'; L.openNotif(n.dataset.key); return; }
  if (e.target.closest('#cam')) { haptic(); L.camera(); }
});

// Swipe up anywhere (except while scrolling a long notification list) to unlock.
(function gestures() {
  let g = null;
  const pick = (list, id) => { for (const t of list) if (t.identifier === id) return t; return null; };
  document.addEventListener('touchstart', e => {
    if (g) return;
    const t = e.changedTouches[0];
    const list = $('#list');
    const inList = list.contains(e.target) && list.scrollHeight > list.clientHeight + 2;
    g = { id: t.identifier, y: t.clientY, x: t.clientX, t: Date.now(), mode: null, dy: 0, ok: !inList || list.scrollTop + list.clientHeight >= list.scrollHeight - 2 };
  }, { passive: true });
  document.addEventListener('touchmove', e => {
    if (!g) return;
    const t = pick(e.touches, g.id); if (!t) return;
    const dy = t.clientY - g.y, dx = t.clientX - g.x;
    if (!g.mode) {
      if (g.ok && dy < -12 && -dy > Math.abs(dx) * 1.2) g.mode = 'up';
      else if (Math.abs(dy) > 12 || Math.abs(dx) > 12) g.mode = 'other';
    }
    if (g.mode === 'up') {
      e.preventDefault();
      g.dy = dy;
      stage.classList.add('drag');
      stage.style.transform = `translateY(${Math.min(0, dy)}px)`;
      stage.style.opacity = String(Math.max(0.2, 1 + dy / innerHeight * 1.6));
    }
  }, { passive: false });
  const end = e => {
    if (!g || !pick(e.changedTouches, g.id)) return;
    if (g.mode === 'up') {
      stage.classList.remove('drag');
      const v = g.dy / Math.max(1, Date.now() - g.t);
      if (g.dy < -innerHeight * 0.18 || v < -0.45) unlock(); else settle();
      suppress = true; setTimeout(() => { suppress = false; }, 300);
    }
    g = null;
  };
  document.addEventListener('touchend', end);
  document.addEventListener('touchcancel', end);
})();

setInterval(renderClock, 1000);
setInterval(renderWeather, 60e3);
window.onShow();

// Shared page frame for the Instrument mockups. Load it in <head>.
// URL: ?theme=light|dark|system  ?lang=en|bn  ?proto=1 (the clickable prototype: the phone alone)  #<state>
//      ?shot=1 (only the phone, scale 1, at 0,0)  ?scroll=N
// Markup it reads: one .phone in a .fit; state buttons [data-s] (data-mask="sal", "bal" or "sal bal": what's hidden,
//   data-auto="#next 2500" to move on by itself in the prototype); theme buttons [data-t];
//   [data-in="state state"] shows only in those states; [data-lang="bn"] or [data-lang="en"] only in that language.
// Going somewhere: [data-go] on anything tappable: "#state" on this page, "page#state" on another, or "back".
//   [data-lang-set="bn|en"] switches the language, then follows its data-go. A top bar's back arrow goes back by itself.
// Bangla: bn/common.js and bn/<page>.js call MOCK.bn({ 'English text': 'বাংলা' }), one entry per text as it sits in
//   one text node; MOCK.bnKeep([...]) lists names that stay as written (from an SMS, or typed by the person).
//   Text with no entry gets weekdays, months, times and Tk turned by rule; digits always become Bangla digits.
//   The SMS itself (.sms, outside .from and its buttons) and [translate="no"] stay as received.
//   Whatever still has Latin letters is listed in body[data-bn-missing] and counted on the frame's chip.
// Hide salary (20 Dec) and Hide balances (21 Dec): the salary and the totals it's part of carry class "sal", balances
// (Money now, accounts, the Cash wallet, balance after, the balance in SMS text) class "bal"; plain text only. Hidden,
// their digits become dots, never blurred; a tap shows one for 5 seconds. What's hidden: the state's data-mask,
// plus in the prototype the Settings switches [data-pref="sal|bal"], or, on a shared copy, its own ?mask= instead of the Settings switches (one page only).
// A [data-copy] link passes the page's .tg.on[data-hide] switches (a share sheet's) as that ?mask=.
const MOCK = (() => {
  const q = new URLSearchParams(location.search), SHOT = q.get('shot') === '1', PROTO = q.get('proto') === '1';
  const LANG = q.get('lang') === 'bn' ? 'bn' : 'en', hooks = [];
  const PAGE = decodeURIComponent(location.pathname.split('/').pop()).replace(/\.html$/, '');
  const NUM = /(?<![A-Za-z])[\d০-৯][\d০-৯,.]*/g;
  let phone, mode = 'light', timer, hintT;
  const sysDark = matchMedia('(prefers-color-scheme: dark)');

  // ---------- Bangla ----------
  const BN = new Map(), KEEP = new Set(), missing = new Set();
  const norm = s => s.replace(/\s+/g, ' ').trim();
  const DIG = '০১২৩৪৫৬৭৮৯';
  const WD = { Sun: 'রবি', Mon: 'সোম', Tue: 'মঙ্গল', Wed: 'বুধ', Thu: 'বৃহস্পতি', Fri: 'শুক্র', Sat: 'শনি' };
  const MO = { Jan: 'জানু', Feb: 'ফেব্রু', Mar: 'মার্চ', Apr: 'এপ্রিল', May: 'মে', Jun: 'জুন', Jul: 'জুলাই', Aug: 'আগস্ট', Sep: 'সেপ্টে', Sept: 'সেপ্টে', Oct: 'অক্টো', Nov: 'নভে', Dec: 'ডিসে' };
  // everyday Bangla names the part of the day, not am or pm
  const part = (h, pm) => { const H = (h % 12) + (pm ? 12 : 0); return H >= 4 && H < 12 ? 'সকাল' : H >= 12 && H < 15 ? 'দুপুর' : H >= 15 && H < 18 ? 'বিকেল' : H >= 18 && H < 20 ? 'সন্ধ্যা' : 'রাত'; };
  const rules = t => t
    .replace(/\b(\d{1,2}):(\d{2}) ?(am|pm)\b/gi, (_, h, m, ap) => `${part(+h, ap.toLowerCase() === 'pm')} ${h}:${m}`)
    .replace(/\b(\d+)(st|nd|rd|th)\b/g, '$1 তারিখ')
    .replace(/\b(\d+(?:\.\d+)?)K\b/g, '$1 হাজার')
    .replace(/\bTk ?/g, '৳')
    .replace(/\b(Sun|Mon|Tue|Wed|Thu|Fri|Sat)\b/g, d => WD[d])
    .replace(/\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sept|Sep|Oct|Nov|Dec)\b/g, m => MO[m]);
  const skip = el => !el || el.closest('script, style, [translate="no"], [data-lang="en"]') || (el.closest('.sms') && !el.closest('.from, .btn'));
  // kept names (Link3, Shwapno) stay as written inside any text, digits included
  let keepRe = null;
  // the placeholder's index is a private-use character, so the digit step below can't turn it into a Bangla digit
  const keepIn = s => { if (!keepRe) return [s, []]; const found = []; return [s.replace(keepRe, k => (found.push(k), `\uE000${String.fromCharCode(0xE100 + found.length - 1)}\uE001`)), found]; };
  const tr = n => {
    const raw = n.nodeValue, t = norm(raw);
    if (!t || !/[A-Za-z0-9]/.test(t) || skip(n.parentElement) || KEEP.has(t)) return;
    const [held, names] = keepIn(BN.has(t) ? BN.get(t) : rules(t));
    const bnText = held.replace(/[0-9]/g, d => DIG[d]);
    if (/[A-Za-z]/.test(bnText)) missing.add(t);
    const out = bnText.replace(/\uE000([\uE100-\uE1FF])\uE001/g, (_, c) => names[c.charCodeAt(0) - 0xE100]);
    const v = raw.match(/^\s*/)[0] + out + raw.match(/\s*$/)[0];
    if (v !== raw) n.nodeValue = v;
  };
  const walk = root => { const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT); for (let n; (n = w.nextNode());) tr(n); };
  let chip;
  const report = () => {
    document.body.dataset.bnMissing = JSON.stringify([...missing]);
    if (chip) { chip.hidden = !missing.size; chip.textContent = `${missing.size} not in Bangla`; chip.title = [...missing].join('\n'); }
  };
  const mo = new MutationObserver(ms => {
    for (const m of ms) m.type === 'characterData' ? tr(m.target) : m.addedNodes.forEach(n => n.nodeType === 3 ? tr(n) : n.nodeType === 1 && walk(n));
    report();
  });
  if (LANG === 'bn') document.write(`<script src="bn/common.js"><\/script><script src="bn/${PAGE}.js"><\/script>`);
  if (PROTO) document.write('<script src="screens.js"><\/script>');

  // ---------- states, theme, salary ----------
  const prefs = () => PROTO ? (sessionStorage.getItem('mock-mask') || '').split(' ').filter(Boolean) : [];
  // what's hidden now: the state's data-mask, plus a shared copy's own ?mask= or else the Settings switches
  const hidden = () => {
    const m = document.querySelector(`[data-s="${phone.dataset.state}"]`)?.getAttribute('data-mask');
    return [...(m == null ? [] : (m.trim() || 'sal').split(/\s+/)), ...(q.has('mask') ? q.get('mask').split(/[ ,]/) : prefs())].filter(Boolean);
  };
  const remask = () => {
    const want = hidden();
    phone.querySelectorAll('.sal, .bal').forEach(e => {
      const on = !e.classList.contains('peek') && want.some(k => e.classList.contains(k));
      if (on) { if (e.dataset.real == null) e.dataset.real = e.textContent; e.textContent = e.dataset.real.replace(NUM, '••••'); }
      else if (e.dataset.real != null) { e.textContent = e.dataset.real; delete e.dataset.real; }
    });
  };
  const setState = s => {
    const all = [...document.querySelectorAll('[data-s]')].map(b => b.dataset.s);
    if (all.length && !all.includes(s)) s = all[0];
    phone.dataset.state = s || '';
    document.querySelectorAll('[data-s]').forEach(x => x.setAttribute('aria-pressed', x.dataset.s === s));
    document.querySelectorAll('[data-in]').forEach(e => e.toggleAttribute('hidden', !e.dataset.in.split(' ').includes(s)));
    resetTaps();
    hooks.forEach(f => f(s));
    remask();
    clearTimeout(timer);
    const auto = document.querySelector(`[data-s="${s}"]`)?.dataset.auto;
    if (PROTO && auto) { const [to, ms] = auto.split(' '); timer = setTimeout(() => go(to, undefined, true), +ms || 2000); }
    const sel = document.querySelector('.ptb select'), pl = document.querySelector('.plink');
    if (sel) sel.value = `${PAGE}#${s}`;
    if (pl) pl.href = url(null, s, { proto: 1 });
  };
  // System follows this computer's light or dark setting, the way the app follows the phone's
  const setTheme = t => {
    if (!['light', 'dark', 'system'].includes(t)) t = 'light';
    mode = t; phone.dataset.theme = t === 'system' ? (sysDark.matches ? 'dark' : 'light') : t;
    document.querySelectorAll('[data-t]').forEach(x => x.setAttribute('aria-pressed', x.dataset.t === t));
  };

  // ---------- going from screen to screen; the theme, language and prototype mode travel along ----------
  const url = (page, st, extra = {}) => {
    const p = new URLSearchParams(location.search);
    ['shot', 'scroll', 'mask'].forEach(k => p.delete(k));
    for (const k in extra) extra[k] == null ? p.delete(k) : p.set(k, extra[k]);
    const s = p.toString();
    return (page || PAGE) + '.html' + (s ? '?' + s : '') + (st ? '#' + st : '');
  };
  const go = (to, extra, replace) => {
    if (!to) { if (extra) location.replace(url(null, phone.dataset.state, extra)); return; }
    if (to === 'back') { if (history.length > 1) history.back(); else location.href = url('home-b-instrument', 'track', extra); return; }
    const [page, st = ''] = to.split('#');
    if ((!page || page === PAGE) && !extra) {
      // back to the screen this one was opened from: step back, so Back never loops or reopens a closed sheet
      if (st && history.state && history.state.from === st) { history.back(); return; }
      history[replace ? 'replaceState' : 'pushState'](replace ? history.state : { from: phone.dataset.state }, '', url(null, st));
      setState(st);
      phone.querySelector('.scroll')?.scrollTo(0, 0);
      return;
    }
    location[replace ? 'replace' : 'assign'](url(page || PAGE, st, extra));
  };
  const setLang = l => go(null, { lang: l === 'bn' ? 'bn' : null });

  // ---------- taps respond (decided 20 Dec): controls react, but nothing typed is added to any list ----------
  const ICON = d => `<svg class="i" viewBox="0 0 24 24">${d}</svg>`;
  const CHECK = '<path d="M20 6 9 17l-5-5"/>', DEL = '<path d="M21 4H8l-7 8 7 8h13a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2Z"/><path d="m18 9-6 6"/><path d="m12 9 6 6"/>';
  const shown = el => !!el && el.getClientRects().length > 0;
  const latin = s => s.replace(/[০-৯]/g, c => DIG.indexOf(c));
  const local = s => LANG === 'bn' ? s.replace(/[0-9]/g, d => DIG[d]) : s;
  // taka grouped the Bangladeshi way: 1,00,000
  const grp = n => n.length > 3 ? n.slice(0, -3).replace(/\B(?=(\d{2})+$)/g, ',') + ',' + n.slice(-3) : n;
  const textOf = el => { const w = document.createTreeWalker(el.querySelector('.v') || el, NodeFilter.SHOW_TEXT); for (let n; (n = w.nextNode());) if (n.nodeValue.trim() && !n.parentElement.closest('small, svg')) return n; };
  const numOf = el => { const w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT); for (let n; (n = w.nextNode());) if (/[\d০-৯]/.test(n.nodeValue)) return n; };
  let layer, padFor, padFresh = true, floatPad;
  const closeLayer = () => { layer?.forEach(e => e.remove()); layer = null; };
  const focusOn = w => { phone.querySelectorAll('.well.focus').forEach(x => x !== w && x.classList.remove('focus')); w?.classList.add('focus'); };
  const setText = (el, v) => { const n = textOf(el); if (n) n.nodeValue = n.nodeValue.replace(n.nodeValue.trim(), v); };

  // [data-opts="A|B|C"]: a dropdown's choices; the pick replaces the shown value (.v inside it, or its first text)
  const menu = el => {
    const p = phone.getBoundingClientRect(), r = el.getBoundingClientRect(), k = p.width / 360, cur = textOf(el)?.nodeValue.trim();
    const m = document.createElement('div');
    m.className = 'menu';
    m.innerHTML = el.dataset.opts.split('|').map(o => `<span>${o}</span>`).join('');
    m.style.left = (r.left - p.left) / k + 'px'; m.style.width = Math.max(160, r.width / k) + 'px';
    phone.append(m);
    const top = (r.bottom - p.top) / k + 4, h = m.offsetHeight;
    m.style.top = (top + h > 780 ? Math.max(8, (r.top - p.top) / k - h - 4) : top) + 'px';
    m._for = el; layer = [m];
    // after the Bangla pass has turned the choices, so they compare in the same language
    queueMicrotask(() => m.querySelectorAll('span').forEach(s => s.classList.toggle('on', s.textContent.trim() === cur)));
  };

  // [data-date]: the date dialog; the day picked replaces the shown date, written like "Thu 31 Dec"
  const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  const WDS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
  const TODAY = new Date(2026, 11, 20); // the example data's today, Sun 20 Dec
  const dateDlg = (el, shownMonth) => {
    closeLayer();
    const cur = Object.entries(MO).reduce((t, [en, bn]) => t.replace(bn, en), latin(textOf(el)?.nodeValue || '')), mm = cur.match(/(\d{1,2}) (Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sept?|Oct|Nov|Dec)(?: (\d{4}))?/);
    // shortcut: a date with no year is read as Sep 2026 to Aug 2027, the example data's span; widen it if the data does
    const mi = mm ? ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'].indexOf(mm[2].slice(0, 3)) : TODAY.getMonth();
    const picked = mm ? new Date(mm[3] ? +mm[3] : mi >= 8 ? 2026 : 2027, mi, +mm[1]) : null;
    const base = shownMonth || new Date((picked || TODAY).getFullYear(), (picked || TODAY).getMonth(), 1);
    const same = (a, b) => !!(a && b) && a.toDateString() === b.toDateString();
    const heads = LANG === 'bn' ? ['র', 'সো', 'ম', 'বু', 'বৃ', 'শু', 'শ'] : ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
    const days = new Date(base.getFullYear(), base.getMonth() + 1, 0).getDate();
    let cells = heads.map(h => `<i>${h}</i>`).join('') + '<span></span>'.repeat(base.getDay());
    for (let d = 1; d <= days; d++) { const dt = new Date(base.getFullYear(), base.getMonth(), d); cells += `<b data-d="${d}" class="${[same(dt, TODAY) && 'today', same(dt, picked) && 'on'].filter(Boolean).join(' ')}">${d}</b>`; }
    const s = document.createElement('div'); s.className = 'scrim';
    const g = document.createElement('div'); g.className = 'dlg datep';
    g.innerHTML = `<div class="dh"><b><span>${MONTHS[base.getMonth()]}</span> ${base.getFullYear()}</b><span class="ib" data-m="-1" title="Last month">${ICON('<path d="m15 18-6-6 6-6"/>')}</span><span class="ib" data-m="1" title="Next month">${ICON('<path d="m9 18 6-6-6-6"/>')}</span></div><div class="dg">${cells}</div><div class="acts"><span class="btn text" data-x>Cancel</span></div>`;
    phone.append(s, g);
    g._for = el; g._month = base; g._year = !!(mm && mm[3]); layer = [s, g];
  };

  // [data-pad]: an amount typed on the app's number pad. The first key after opening starts it afresh;
  // [data-echo] figures on show (like "Save Tk 60") follow it. A screen without its own pad gets the kit's pad.
  const openPad = el => {
    if (padFor !== el) { padFor = el; padFresh = true; }
    focusOn(el.closest('.well') || (el.matches('.well') ? el : null));
    if ([...phone.querySelectorAll('.pad')].some(p => shown(p) && !p.closest('.float'))) return;
    if (!floatPad) {
      floatPad = document.createElement('div'); floatPad.className = 'padp float';
      floatPad.innerHTML = `<div class="pad">${[...'123456789'].map(d => `<span>${d}</span>`).join('')}<span class="k2">000</span><span>0</span><span class="k2">${ICON(DEL)}</span></div><div class="navbar clear"><i></i></div>`;
      phone.append(floatPad);
    }
    floatPad.hidden = false;
    // lift the field above the pad, as Android scrolls a focused field into view
    const sc = el.closest('.scroll'), over = el.getBoundingClientRect().bottom - floatPad.getBoundingClientRect().top + 16;
    if (sc && over > 0) sc.scrollTop += over / (phone.getBoundingClientRect().width / 360);
  };
  const padKey = key => {
    const el = padFor && shown(padFor) ? padFor : [...phone.querySelectorAll('[data-pad]')].find(shown);
    const n = el && numOf(el); if (!n) return;
    if (el !== padFor) { padFor = el; padFresh = true; }
    const m = n.nodeValue.match(/[\d০-৯][\d০-৯,.]*/);
    let d = key === 'del' || !padFresh ? latin(m[0]).replace(/\D/g, '') : '';
    padFresh = false;
    d = key === 'del' ? d.slice(0, -1) : (d + key).replace(/^0+(?=\d)/, '').slice(0, 9);
    const v = local(grp(d || '0'));
    n.nodeValue = n.nodeValue.replace(m[0], v);
    phone.querySelectorAll('[data-echo]').forEach(e => { const t = shown(e) && numOf(e); if (t) t.nodeValue = t.nodeValue.replace(/[\d০-৯][\d০-৯,.]*/, v); });
  };

  // a check replaces a category chip's colour dot while it's picked
  const chipOn = (c, on) => {
    c.classList.toggle('on', on);
    c.querySelectorAll('.ck').forEach(x => x.remove());
    const dot = c.querySelector('.dot'), icon = c.querySelector('svg:not(.ck)');
    if (dot) dot.hidden = on;
    if (on && (dot || !icon)) c.insertAdjacentHTML('afterbegin', ICON(CHECK).replace('class="i"', 'class="i ck"'));
    if (!on && icon && icon.querySelector('use[href="#i-check"]')) icon.remove();
  };

  // returns true when the tap was a control's own
  const react = t => {
    if (layer) {
      const [a, b] = layer, dlg = b || a;
      if (a.matches('.menu')) { const o = t.closest('.menu > span'); if (o) setText(a._for, o.textContent.trim()); closeLayer(); return true; }
      const mv = t.closest('[data-m]'), day = t.closest('.dg b');
      if (mv) { const m = dlg._month; dateDlg(dlg._for, new Date(m.getFullYear(), m.getMonth() + +mv.dataset.m, 1)); return true; }
      if (day) { const m = dlg._month, dt = new Date(m.getFullYear(), m.getMonth(), +day.dataset.d); setText(dlg._for, `${WDS[dt.getDay()]} ${dt.getDate()} ${MONTHS[dt.getMonth()].slice(0, 3)}${dlg._year ? ' ' + dt.getFullYear() : ''}`); closeLayer(); return true; }
      if (t.closest('[data-x]') || !t.closest('.datep')) closeLayer();
      return true;
    }
    const key = t.closest('.pad > span');
    if (key) { const k = latin(key.textContent.trim()) || (key.querySelector('svg') ? 'del' : ''); if (k) padKey(k); return true; }
    if (floatPad && !floatPad.hidden && !t.closest('.padp.float, [data-pad]')) floatPad.hidden = true;
    const el = t.closest('[data-opts], [data-date], [data-pad]');
    if (el) { el.dataset.opts ? menu(el) : el.hasAttribute('data-date') ? dateDlg(el) : openPad(el); if (!el.hasAttribute('data-pad')) focusOn(null); return true; }
    const row = t.closest('.opt, .pick, .r, .li, .well');
    const own = t.closest('.tg, .cb, .rb'), inRow = row && row.querySelectorAll('.tg, .cb, .rb');
    const c = own || (inRow && inRow.length === 1 && inRow[0]);
    if (c) {
      if (c.matches('.rb')) (c.closest('[data-group]') || (row ? row.parentElement : c.parentElement)).querySelectorAll('.rb').forEach(r => { r.classList.toggle('on', r === c); r.setAttribute('aria-checked', r === c); });
      else { c.classList.toggle('on'); c.setAttribute('aria-checked', c.classList.contains('on')); }
      if (c.dataset.pref && PROTO) { const k = c.dataset.pref, l = prefs().filter(x => x !== k); sessionStorage.setItem('mock-mask', (c.classList.contains('on') ? [...l, k] : l).join(' ')); remask(); }
      return true;
    }
    const sg = t.closest('.seg > span');
    if (sg) { [...sg.parentElement.children].forEach(x => x.classList.toggle('on', x === sg)); return true; }
    const fc = t.closest('.fc');
    if (fc) {
      const one = fc.parentElement.hasAttribute('data-one');
      if (one) fc.parentElement.querySelectorAll('.fc').forEach(x => x !== fc && chipOn(x, false));
      chipOn(fc, one || !fc.classList.contains('on'));
      return true;
    }
    if (row && row.matches('.well')) { focusOn(row); return true; }
    return false;
  };
  // a hidden figure shows for 5 seconds when tapped, like bKash's Tap for Balance
  const peek = t => {
    const f = t.closest('.sal, .bal');
    // paper and Android's notifications can't be tapped to see: a tap there does what it would anyway
    if (!f || f.closest('.paper, .nt') || (f.dataset.real == null && !f.classList.contains('peek'))) return false;
    f.classList.add('peek'); remask(); clearTimeout(f._peek);
    f._peek = setTimeout(() => { f.classList.remove('peek'); remask(); }, 5000);
    return true;
  };
  const resetTaps = () => { phone.querySelectorAll('.peek').forEach(f => { clearTimeout(f._peek); f.classList.remove('peek'); }); closeLayer(); if (floatPad) floatPad.hidden = true; padFor = null; padFresh = true; };

  // ?scan=1 lists, per state, anything that looks tappable but does nothing, in <pre id="scan"> (read it with --dump-dom).
  // A row that is read-only in the app too carries data-static.
  const TAPPABLE = '.btn, .ib, .fab, .tagbtn, .fc, .li, .r, .opt, .pick, .well.sel, .seg > span, .tg, .cb, .rb, .chip, .tabs > div:not(.on), [role="button"], a, .sr, .srow, .link, :has(> svg > use[href="#i-right"])';
  const GO = '[data-go], [data-lang-set], [data-opts], [data-date], [data-pad], [data-static]';
  // a chip with its own icon (a date, a tag, More) opens something, so toggling isn't enough
  const acts = e => e.matches('.fc') && [...e.querySelectorAll('use')].some(u => u.getAttribute('href') !== '#i-check');
  const scan = () => {
    const out = [];
    for (const s of [...document.querySelectorAll('[data-s]')].map(b => b.dataset.s)) {
      setState(s);
      phone.querySelectorAll(TAPPABLE).forEach(e => {
        if (!shown(e) || e.closest(GO) || e.querySelector(GO) || e.closest('.pad') || (e.closest('.tg, .cb, .rb, .seg > span, .fc') && !acts(e)) || e.querySelector('.tg, .cb, .rb, .seg')) return;
        out.push(`${s}\t${(e.title || e.textContent || e.className).replace(/\s+/g, ' ').trim().slice(0, 70)}`);
      });
    }
    const pre = document.createElement('pre'); pre.id = 'scan'; pre.textContent = `${out.length} dead\n` + out.join('\n');
    document.body.append(pre);
  };

  const frame = () => {
    const langBtns = '<button data-l="en">English</button><button data-l="bn" lang="bn">বাংলা</button>';
    if (PROTO) {
      const opts = (window.SCREENS || []).map(g => `<optgroup label="${g.title}">${g.states.map(([s, l]) => `<option value="${g.page}#${s}">${l}</option>`).join('')}</optgroup>`).join('');
      const bar = document.createElement('div');
      bar.className = 'ptb';
      bar.innerHTML = `<b>Taka Kothay prototype</b><button data-p="restart">Start again</button>
        <select aria-label="Go to a screen">${opts}</select>
        <span class="grp"><button data-t="light">Light</button><button data-t="dark">Dark</button><button data-t="system">System</button></span>
        <span class="grp">${langBtns}</span>
        <button data-p="hints" aria-pressed="false">Show tap areas</button><a href="index.html">All mockups</a>`;
      document.querySelector('.stage').prepend(bar);
      bar.querySelector('select').addEventListener('change', e => go(e.target.value));
      bar.querySelector('[data-p="restart"]').addEventListener('click', () => { sessionStorage.removeItem('mock-mask'); location.href = url('02-first-open', 'welcome'); });
      bar.querySelector('[data-p="hints"]').addEventListener('click', e => e.target.setAttribute('aria-pressed', phone.classList.toggle('hints')));
    } else {
      const states = document.querySelector('.states');
      if (states) {
        states.insertAdjacentHTML('beforeend', `<span class="gap"></span><span role="group" aria-label="Language" style="display:contents">${langBtns}</span><a class="plink" href="${url(null, location.hash.slice(1), { proto: 1 })}">Prototype</a><span class="bnmiss" hidden></span>`);
        chip = states.querySelector('.bnmiss');
      }
    }
    document.querySelectorAll('[data-l]').forEach(b => { b.setAttribute('aria-pressed', b.dataset.l === LANG); b.addEventListener('click', () => setLang(b.dataset.l)); });
  };

  document.addEventListener('DOMContentLoaded', () => {
    phone = document.querySelector('.phone');
    phone.lang = LANG;
    const fit = document.querySelector('.fit');
    if (SHOT) document.body.classList.add('shot');
    if (PROTO) document.body.classList.add('proto');
    frame();
    sysDark.addEventListener('change', () => { if (mode === 'system') setTheme('system'); });
    document.querySelectorAll('[data-s]').forEach(b => b.addEventListener('click', () => { setState(b.dataset.s); history.replaceState(null, '', url(null, b.dataset.s)); }));
    document.querySelectorAll('[data-t]').forEach(b => b.addEventListener('click', () => { setTheme(b.dataset.t); history.replaceState(null, '', url(null, phone.dataset.state, { theme: b.dataset.t })); }));
    phone.querySelectorAll('.tb.back > .ib:first-child').forEach(b => { if (!b.dataset.go) b.dataset.go = 'back'; });
    document.addEventListener('click', e => {
      if (layer && react(e.target)) return;
      if (phone.contains(e.target) && peek(e.target)) return;
      const t = e.target.closest('[data-go], [data-lang-set]');
      // [data-replace] and a top bar's back arrow replace the history entry instead of adding one
      const copy = t?.hasAttribute('data-copy') ? [...phone.querySelectorAll('.tg.on[data-hide]')].map(x => x.dataset.hide).join(' ') : null;
      if (t) { e.preventDefault(); const l = t.dataset.langSet; go(t.dataset.go, l && l !== LANG ? { lang: l === 'bn' ? 'bn' : null } : copy != null ? { mask: copy } : undefined, t.hasAttribute('data-replace') || t.matches('.tb.back > .ib:first-child')); return; }
      // a tap on nothing shows what can be tapped
      if (phone.contains(e.target) && react(e.target)) return;
      if (PROTO && phone.contains(e.target)) { phone.classList.add('hint'); clearTimeout(hintT); hintT = setTimeout(() => phone.classList.remove('hint'), 700); }
    });
    addEventListener('hashchange', () => setState(location.hash.slice(1)));
    addEventListener('popstate', () => setState(location.hash.slice(1)));
    const size = () => { const k = SHOT ? 1 : Math.min(1, (innerHeight - fit.getBoundingClientRect().top - 12) / 800); phone.style.transform = `scale(${k})`; fit.style.height = 800 * k + 'px'; fit.style.width = 360 * k + 'px'; };
    addEventListener('resize', size); size();
    if (PROTO) phone.querySelectorAll('[data-pref], .tg[data-hide]').forEach(c => { const on = prefs().includes(c.dataset.pref || c.dataset.hide); c.classList.toggle('on', on); c.setAttribute('aria-checked', on); });
    setState(location.hash.slice(1));
    setTheme(q.get('theme') || 'light');
    if (LANG === 'bn') { walk(phone); mo.observe(phone, { subtree: true, childList: true, characterData: true }); report(); }
    const sc = phone.querySelector('.scroll');
    if (q.get('scan') === '1') document.fonts.ready.then(scan);
    if (sc && q.get('scroll')) document.fonts.ready.then(() => { sc.scrollTop = +q.get('scroll'); sc.dispatchEvent(new Event('scroll')); });
  });

  return {
    q, SHOT, PROTO, LANG, PAGE, onState: f => hooks.push(f), setState, setTheme, remask, hidden, go,
    bn: o => { for (const k in o) BN.set(norm(k), o[k]); },
    bnKeep: a => { a.forEach(k => KEEP.add(norm(k))); const esc = [...KEEP].sort((x, y) => y.length - x.length).map(k => k.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')); keepRe = new RegExp(`(?<![A-Za-z0-9])(?:${esc.join('|')})(?![A-Za-z0-9])`, 'g'); },
    missing: () => [...missing],
  };
})();

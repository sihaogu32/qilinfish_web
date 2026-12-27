/* article-canvas: the canvas page (畫布版). The server built the structure (B18, map.html); this script only zooms.
   Layer 0 the whole (B6), layer 1 one topic circle (B7), layer 2 one fact point with its evidence cards (B8).
   The path is the reading order, data-step on the page (B11, D18); the seen marks live in localStorage, per slug (B10).
   Narrow screens (≤ 640px, B15): layer 0 is a vertical path, layers open by a tap, layers 1 and 2 fill the screen,
   a swipe left is the next step and a swipe right the previous one.
   States: 'L0', 'T:<topic id>', 'F:<fact number>'. No third-party code (B14): CSS transforms driven by Web Animations.
   Without JavaScript none of this runs and the page stays AC1's nested outline (B17). */
(function () {
  'use strict';
  var html = document.documentElement;
  var main = document.querySelector('main.cv-page');
  if (!main || !('animate' in Element.prototype)) { html.classList.remove('cv-js'); return; }
  html.classList.add('cv-js');

  var en = (html.lang || '').indexOf('en') === 0;
  var T = en
    ? { home: 'Overview', up: 'Up one level', fact: 'Fact', of: '/', intro: 'Introduction', claim: 'Claim', facts: function (n) { return n + (n === 1 ? ' fact' : ' facts'); },
        prev: 'Previous', next: 'Next', end: 'Back to overview', seen: 'seen', colon: ': ', off: 'off path', topics: 'Topics',
        subFacts: function (n, k) { return 'seen ' + k + ' / ' + n; } }
    : { home: '全貌', up: '退一層', fact: '事實', of: '/', intro: '前言', claim: '事實說法', facts: function (n) { return n + ' 個事實點'; },
        prev: '上一步', next: '下一步', end: '回到全貌', seen: '看過', colon: '：', off: '路徑外', topics: '主題',
        subFacts: function (n, k) { return '看過 ' + k + ' / ' + n; } };
  var still = window.matchMedia('(prefers-reduced-motion: reduce)');   // interface-polish behaviour 23: every step at once
  var D_ZOOM = 650, D_FACT = 420, D_FADE = 200, D_SLIDE = 180; // ms (P6)

  var narrow = window.matchMedia('(max-width: 640px)');
  var mobile = function () { return narrow.matches; };
  var mk = function (tag, cls, txt) { var e = document.createElement(tag); if (cls) e.className = cls; if (txt != null) e.textContent = txt; return e; };
  var $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };

  // ---------- the structure, as the server wrote it (AC1 notes, 頁面結構) ----------
  var head = main.querySelector('header.cv-head');
  var preface = main.querySelector('section.cv-layer0');
  var topics = $$('section.cv-topic[data-topic]', main).map(function (sec, i) {
    return {
      sec: sec, id: sec.dataset.topic, n: String(i + 1).padStart(2, '0'),
      title: sec.querySelector('.cv-topic__title').textContent.trim(),
      facts: $$('sup.cite[data-fact]', sec).map(function (s) { return s.dataset.fact; })
    };
  });
  var tIndex = {}; topics.forEach(function (t, i) { tIndex[t.id] = i; });
  var factTopic = {};
  var introFacts = preface ? $$('sup.cite[data-fact]', preface).map(function (s) { return s.dataset.fact; }) : [];
  introFacts.forEach(function (f) { factTopic[f] = null; });
  topics.forEach(function (t) { t.facts.forEach(function (f) { factTopic[f] = t.id; }); });
  var supOf = function (fid) { return main.querySelector('sup.cite[data-fact="' + fid + '"]'); };

  // the path (B11, D18): layer 0 → the introduction's facts → circle 1 → its facts → … → back to layer 0, in data-step order
  var seq = ['L0'].concat($$('[data-step]', main).sort(function (a, b) { return a.dataset.step - b.dataset.step; }).map(function (e) {
    return e.matches('section.cv-topic') ? 'T:' + e.dataset.topic : 'F:' + e.dataset.fact;
  }), ['L0']);

  // seen marks (B10): which circles and facts this browser has opened, per article; nothing goes to the server
  var KEY = 'qf-canvas-seen:' + (main.dataset.slug || location.pathname);
  var seen;
  try { seen = new Set(JSON.parse(localStorage.getItem(KEY) || '[]')); } catch (e) { seen = new Set(); }
  function markSeen(k) {
    if (k === 'L0' || seen.has(k)) return;
    seen.add(k);
    try { localStorage.setItem(KEY, JSON.stringify(Array.from(seen))); } catch (e) { /* private mode or full: the marks last this visit only */ }
  }

  // ---------- build the canvas ----------
  var nav = document.querySelector('.qf-nav');
  var setNav = function () { html.style.setProperty('--cv-nav', (nav ? nav.getBoundingClientRect().height : 0) + 'px'); };
  setNav();

  var bar = mk('div', 'cv-bar'); var crumb = mk('div', 'cv-crumb'); bar.appendChild(crumb);
  var sw = main.querySelector('.cv-switch'); if (sw) bar.appendChild(sw); // the view switch stays at the top (B3, AC3)
  main.insertBefore(bar, main.firstChild);

  var stage = mk('div', 'cv-stage'); var world = mk('div', 'cv-world'); stage.appendChild(world);
  var hero = mk('div', 'cv-hero');
  if (main.dataset.hero) { hero.style.backgroundImage = 'url("' + main.dataset.hero + '")'; } // P3: the hero picture, not the clip
  if (main.dataset.aiNote) hero.appendChild(mk('span', 'ab-ai', main.dataset.aiNote));
  world.appendChild(hero);
  var l0 = mk('div', 'cv-l0 bl-prose');
  if (head) l0.appendChild(head);
  if (preface) l0.appendChild(preface);
  world.appendChild(l0);
  var svgNS = 'http://www.w3.org/2000/svg';
  var svg = document.createElementNS(svgNS, 'svg'); svg.setAttribute('class', 'cv-path'); svg.setAttribute('aria-hidden', 'true'); world.appendChild(svg);
  world.appendChild(mk('h2', 'cv-pathhead', T.topics));
  var nodes = topics.map(function (t) {
    var b = mk('button', 'cv-node'); b.type = 'button'; b.dataset.topic = t.id;
    b.append(mk('span', 'cv-node__n', t.n), mk('span', 'cv-node__t', t.title), mk('span', 'cv-node__c', T.facts(t.facts.length)), mk('span', 'cv-node__seen'));
    b.addEventListener('click', function () { go('T:' + t.id); });
    world.appendChild(b); return b;
  });
  main.insertBefore(stage, bar.nextSibling);

  // layer 1: sub-circles (H3) at the head of each topic
  topics.forEach(function (t) {
    var subs = $$('section.cv-sub', t.sec);
    if (!subs.length) return;
    var ol = mk('ol', 'cv-subs');
    subs.forEach(function (s, k) {
      var li = mk('li'); var b = mk('button', 'cv-subc'); b.type = 'button'; b.dataset.sub = s.id;
      b.append(mk('span', 'cv-subc__n', t.n + '.' + (k + 1)), mk('span', 'cv-subc__t', s.querySelector('.cv-sub__title').textContent.trim()),
        mk('span', 'cv-subc__c', T.facts($$('sup.cite[data-fact]', s).length)));
      b.addEventListener('click', function () { s.scrollIntoView({ behavior: still.matches ? 'auto' : 'smooth', block: 'start' }); });
      li.appendChild(b); ol.appendChild(li);
    });
    t.sec.insertBefore(ol, t.sec.querySelector('.cv-topic__title').nextSibling);
  });

  // fact points: every evidence mark is a button (B7)
  $$('sup.cite[data-fact]', main).forEach(function (s) {
    s.tabIndex = 0; s.setAttribute('role', 'button');
    $$('a', s).forEach(function (a) { a.tabIndex = -1; });
  });
  main.addEventListener('click', function (e) {
    var s = e.target.closest('sup.cite[data-fact]');
    if (s && !e.target.closest('.cv-l2')) { e.preventDefault(); go('F:' + s.dataset.fact); }
  });
  main.addEventListener('keydown', function (e) {
    var s = e.target.closest && e.target.closest('sup.cite[data-fact]');
    if (s && (e.key === 'Enter' || e.key === ' ')) { e.preventDefault(); go('F:' + s.dataset.fact); }
  });

  // layer 2 and the bottom bar
  var l2 = mk('section', 'cv-l2'); l2.setAttribute('aria-live', 'polite'); var l2in = mk('div', 'cv-l2__in'); l2.appendChild(l2in);
  main.appendChild(l2);
  var ctl = mk('nav', 'cv-ctl');
  var btn = function (cls, ico, lab, icoLast) {
    var b = mk('button', cls); b.type = 'button';
    var i = mk('span', 'cv-ico', ico), l = mk('span', 'cv-lab', lab);
    if (icoLast) b.append(l, i); else b.append(i, l);
    return b;
  };
  var bHome = btn('cv-home', '⌂', T.home), bUp = btn('cv-up', '↑', T.up);
  bHome.setAttribute('aria-label', T.home); bUp.setAttribute('aria-label', T.up);
  var bPrev = btn('cv-prev', '←', T.prev), pos = mk('span', 'cv-pos'), bNext = btn('cv-next', '→', T.next, true);
  ctl.append(bHome, bUp, bPrev, pos, bNext); main.appendChild(ctl);
  bHome.addEventListener('click', function () { go('L0'); });
  bUp.addEventListener('click', function () { up(); });
  bPrev.addEventListener('click', function () { prev(); });
  bNext.addEventListener('click', function () { next(); });

  // ---------- layer 0 layout: the circles on a snake path, 2 rows × 3 columns (P4) ----------
  var W, H, geo = [];
  function layout() {
    if (mobile()) { // the vertical path is plain CSS flow
      world.removeAttribute('style'); nodes.forEach(function (b) { b.removeAttribute('style'); }); svg.innerHTML = '';
      return;
    }
    W = stage.clientWidth; H = stage.clientHeight;
    world.style.width = W + 'px'; world.style.height = H + 'px';
    var N = topics.length; if (!N) return;
    var cols = Math.min(3, N), rows = Math.ceil(N / cols);
    var x0 = 600, x1 = W - 48, y0 = 24, y1 = H - 96;
    var cw = (x1 - x0) / cols, ch = (y1 - y0) / rows;
    var d = Math.min(cw * 0.86, ch * 0.8, 260);
    geo = topics.map(function (t, i) {
      var r = Math.floor(i / cols), c = i % cols; if (r % 2) c = cols - 1 - c;
      return { cx: x0 + cw * (c + 0.5), cy: y0 + ch * (r + 0.5) + (c % 2 ? 16 : -16), d: d };
    });
    nodes.forEach(function (b, i) {
      var g = geo[i];
      b.style.left = g.cx - g.d / 2 + 'px'; b.style.top = g.cy - g.d / 2 + 'px';
      b.style.width = b.style.height = g.d + 'px'; b.style.padding = '0 ' + Math.round(g.d * 0.14) + 'px';
    });
    svg.setAttribute('width', W); svg.setAttribute('height', H);
    var p = 'M ' + geo[0].cx + ' ' + geo[0].cy;
    for (var i = 1; i < geo.length; i++) {
      var a = geo[i - 1], b = geo[i], mx = (a.cx + b.cx) / 2, my = (a.cy + b.cy) / 2;
      p += ' Q ' + (mx + (b.cy - a.cy) * 0.25) + ' ' + (my - (b.cx - a.cx) * 0.12) + ' ' + b.cx + ' ' + b.cy;
    }
    svg.innerHTML = '<path d="' + p + '"/>';
  }
  layout();
  addEventListener('resize', function () { setNav(); if (cur === 'L0') layout(); });
  narrow.addEventListener('change', function () { if (cur === 'L0') layout(); });

  // ---------- states ----------
  var cur = 'L0', busy = false, pathIdx = 0;
  var layer = function (k) { return k === 'L0' ? 0 : k.charAt(0) === 'T' ? 1 : 2; };
  var parentOf = function (k) {
    if (k === 'L0') return null;
    if (k.charAt(0) === 'T') return 'L0';
    var t = factTopic[k.slice(2)]; return t ? 'T:' + t : 'L0';
  };
  var topicOf = function (k) { return k.charAt(0) === 'T' ? k.slice(2) : k.charAt(0) === 'F' ? factTopic[k.slice(2)] || null : null; };
  var known = function (k) { return k === 'L0' || (k.charAt(0) === 'T' && k.slice(2) in tIndex) || (k.charAt(0) === 'F' && k.slice(2) in factTopic); };
  var wait = function (a) { return a.finished.then(function () {}, function () {}); };
  var zoomState = null, factAnim = null;
  var frames = []; // one entry per animated step, for the evidence (frame times)

  function meter(kind) {
    var ts = [], on = true;
    (function tick(t) { if (!on) return; ts.push(t); requestAnimationFrame(tick); })(performance.now());
    return function () {
      on = false;
      var dt = ts.slice(1).map(function (t, i) { return t - ts[i]; });
      var sum = dt.reduce(function (a, b) { return a + b; }, 0);
      frames.push({ kind: kind, frames: dt.length, avgMs: +(sum / Math.max(1, dt.length)).toFixed(2), maxMs: +Math.max.apply(null, [0].concat(dt)).toFixed(2) });
    };
  }
  function center(el) { var r = el.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; }
  // transform-origin is relative to the element's own box
  function originIn(el, c) { var r = el.getBoundingClientRect(); return (c.x - r.left) + 'px ' + (c.y - r.top) + 'px'; }

  // layer 0 → layer 1: the world zooms into the circle until it covers the screen, then the topic fades in
  function zoomIn(tid, sp) {
    if (mobile()) return openIn(tid, sp);
    var i = tIndex[tid], g = geo[i], t = topics[i];
    var s = Math.hypot(W, H) / g.d * 1.05, tx = W / 2 - g.cx * s, ty = H / 2 - g.cy * s;
    zoomState = { s: s, tx: tx, ty: ty };
    var stop = meter('L0→L1');
    var a = world.animate([{ transform: 'translate(0px,0px) scale(1)' }, { transform: 'translate(' + tx + 'px,' + ty + 'px) scale(' + s + ')' }],
      { duration: D_ZOOM * sp, easing: 'cubic-bezier(.55,0,.3,1)', fill: 'forwards' });
    nodes[i].animate([{ background: 'rgba(13,13,17,.9)' }, { background: 'rgb(10,10,12)' }], { duration: D_ZOOM * sp, easing: 'ease-in', fill: 'forwards' });
    return wait(a).then(function () {
      stop();
      t.sec.scrollTop = 0; t.sec.classList.add('is-open');
      return wait(t.sec.animate([{ opacity: 0, transform: 'scale(.985)' }, { opacity: 1, transform: 'none' }], { duration: D_FADE * sp, easing: 'ease-out' }));
    }).then(function () { stage.style.visibility = 'hidden'; });
  }
  // layer 1 → layer 0
  function zoomOut(tid, sp) {
    if (mobile()) return openOut(tid, sp);
    var i = tIndex[tid], t = topics[i];
    stage.style.visibility = '';
    var stop = meter('L1→L0');
    return wait(t.sec.animate([{ opacity: 1 }, { opacity: 0 }], { duration: D_FADE * 0.8 * sp, fill: 'forwards' })).then(function () {
      t.sec.classList.remove('is-open'); t.sec.getAnimations().forEach(function (a) { a.cancel(); });
      var z = zoomState || { s: 1, tx: 0, ty: 0 };
      world.getAnimations().forEach(function (a) { a.cancel(); }); nodes[i].getAnimations().forEach(function (a) { a.cancel(); });
      return wait(world.animate([{ transform: 'translate(' + z.tx + 'px,' + z.ty + 'px) scale(' + z.s + ')' }, { transform: 'translate(0px,0px) scale(1)' }],
        { duration: D_ZOOM * sp, easing: 'cubic-bezier(.55,0,.3,1)' }));
    }).then(function () { zoomState = null; stop(); });
  }
  // narrow screens: the topic grows out of its circle on the path and fills the screen (a tap, no pinch: B15)
  function openIn(tid, sp) {
    var i = tIndex[tid], t = topics[i], c = center(nodes[i].querySelector('.cv-node__n'));
    var stop = meter('L0→L1');
    t.sec.scrollTop = 0; t.sec.classList.add('is-open'); t.sec.style.transformOrigin = originIn(t.sec, c);
    return wait(t.sec.animate([{ opacity: 0, transform: 'scale(.4)' }, { opacity: 1, transform: 'none' }], { duration: D_ZOOM * 0.6 * sp, easing: 'cubic-bezier(.2,.7,.2,1)' }))
      .then(function () { stage.style.visibility = 'hidden'; t.sec.style.transformOrigin = ''; stop(); });
  }
  function openOut(tid, sp) {
    var i = tIndex[tid], t = topics[i];
    stage.style.visibility = '';
    nodes[i].scrollIntoView({ block: 'nearest' });
    t.sec.style.transformOrigin = originIn(t.sec, center(nodes[i].querySelector('.cv-node__n')));
    var stop = meter('L1→L0');
    return wait(t.sec.animate([{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'scale(.4)' }], { duration: D_ZOOM * 0.5 * sp, easing: 'cubic-bezier(.5,0,.8,.3)', fill: 'forwards' }))
      .then(function () { t.sec.classList.remove('is-open'); t.sec.getAnimations().forEach(function (a) { a.cancel(); }); t.sec.style.transformOrigin = ''; stop(); });
  }
  function hostOf(fid) { var tid = factTopic[fid]; return tid ? topics[tIndex[tid]].sec : stage; }
  function here(s) { $$('sup.cite.is-here', main).forEach(function (x) { x.classList.remove('is-here'); }); s.classList.add('is-here'); }
  function bringIntoView(s, host) {
    if (host === stage) return;
    var r = s.getBoundingClientRect(), h = host.getBoundingClientRect();
    if (r.top < h.top + 24 || r.bottom > h.bottom - 24) s.scrollIntoView({ block: 'center' });
  }
  // layer 1 (or layer 0's introduction) → layer 2: the topic grows away from the mark, the fact grows out of it
  function factIn(fid, sp) {
    var host = hostOf(fid), s = supOf(fid);
    bringIntoView(s, host); here(s);
    var c = center(s);
    fillL2(fid);
    var stop = meter('→L2');
    host.style.transformOrigin = originIn(host, c);
    factAnim = host.animate([{ transform: 'scale(1)', opacity: 1 }, { transform: 'scale(4)', opacity: 0 }], { duration: D_FACT * sp, easing: 'cubic-bezier(.5,0,.8,.3)', fill: 'forwards' });
    l2.classList.add('is-open'); l2.scrollTop = 0; l2.style.transformOrigin = originIn(l2, c);
    var b = l2.animate([{ transform: 'scale(.12)', opacity: 0 }, { transform: 'scale(1)', opacity: 1 }], { duration: D_FACT * sp, delay: D_FACT * 0.35 * sp, easing: 'cubic-bezier(.2,.7,.2,1)', fill: 'backwards' });
    return Promise.all([wait(factAnim), wait(b)]).then(stop);
  }
  // layer 2 → layer 1 (or layer 0)
  function factOut(fid, sp) {
    var host = hostOf(fid);
    var stop = meter('L2→');
    var a = l2.animate([{ transform: 'scale(1)', opacity: 1 }, { transform: 'scale(.12)', opacity: 0 }], { duration: D_FACT * sp, easing: 'cubic-bezier(.5,0,.8,.3)', fill: 'forwards' });
    if (factAnim) factAnim.cancel();
    var b = host.animate([{ transform: 'scale(4)', opacity: 0 }, { transform: 'scale(1)', opacity: 1 }], { duration: D_FACT * sp, delay: D_FACT * 0.3 * sp, easing: 'cubic-bezier(.2,.7,.2,1)', fill: 'backwards' });
    return Promise.all([wait(a), wait(b)]).then(function () {
      l2.classList.remove('is-open'); l2.getAnimations().forEach(function (x) { x.cancel(); });
      host.getAnimations().forEach(function (x) { x.cancel(); }); host.style.transformOrigin = '';
      factAnim = null; stop();
    });
  }
  // layer 2 → another fact of the same topic: slide, without going back to layer 1
  function factSlide(from, to, sp) {
    var dir = +to >= +from ? 1 : -1;
    var stop = meter('L2→L2');
    return wait(l2in.animate([{ transform: 'none', opacity: 1 }, { transform: 'translateX(' + (-60 * dir) + 'px)', opacity: 0 }], { duration: D_SLIDE * sp, easing: 'ease-in', fill: 'forwards' })).then(function () {
      var host = hostOf(to), s = supOf(to);
      if (factAnim) factAnim.cancel();
      if (host !== stage) s.scrollIntoView({ block: 'center' }); // the topic underneath follows, so going up lands here
      here(s);
      var c = center(s); host.style.transformOrigin = originIn(host, c); l2.style.transformOrigin = originIn(l2, c);
      factAnim = host.animate([{ transform: 'scale(4)', opacity: 0 }], { duration: sp, fill: 'forwards' });
      fillL2(to); l2.scrollTop = 0;
      l2in.getAnimations().forEach(function (x) { x.cancel(); });
      return wait(l2in.animate([{ transform: 'translateX(' + (60 * dir) + 'px)', opacity: 0 }, { transform: 'none', opacity: 1 }], { duration: (D_SLIDE + 60) * sp, easing: 'ease-out' }));
    }).then(stop);
  }

  // ---------- layer 2 content: the whole block, the mark solid, its sentence highlighted (B8, D15, P11) ----------
  var skipNode = function (n) { return n.nodeType === 1 && (n.matches('sup.cite') || n.classList.contains('cv-elinks')); };
  function textBefore(scope, target) {
    var out = '', done = false;
    (function walk(n) {
      if (done) return;
      if (n === target) { done = true; return; }
      if (n.nodeType === 3) { out += n.data; return; }
      if (n.nodeType !== 1 || skipNode(n)) return;
      for (var c = n.firstChild; c; c = c.nextSibling) walk(c);
    })(scope);
    return out;
  }
  // the sentence just before the mark: from the last sentence end (outside brackets) to the mark (rule-based, P11)
  function sentenceRange(before) {
    var endPos = before.length;
    while (endPos > 0 && /\s/.test(before[endPos - 1])) endPos--;
    var s = before.slice(0, endPos);
    var end = s.replace(/[」』）)"”’\s]+$/, '').length - 1;
    var cut = -1, depth = 0;
    for (var i = 0; i < end; i++) {
      var ch = s[i];
      if ('「『（(“'.indexOf(ch) >= 0) depth++;
      else if ('」』）)”'.indexOf(ch) >= 0) depth = Math.max(0, depth - 1);
      else if (depth === 0 && ('。！？!?'.indexOf(ch) >= 0 || (ch === '.' && /\s/.test(s[i + 1] || '')))) cut = i;
    }
    var st = cut + 1;
    while (st < endPos && /[\s」』）)\]"”’,，、；;:：]/.test(s[st])) st++;
    return st < endPos ? [st, endPos] : null;
  }
  // a mark right after another mark (no words between) belongs to the same sentence
  function rangeFor(scope, sup) {
    var before = textBefore(scope, sup);
    var list = $$('sup.cite', scope), i = list.indexOf(sup);
    if (i > 0 && !before.slice(textBefore(scope, list[i - 1]).length).trim()) return rangeFor(scope, list[i - 1]);
    return sentenceRange(before);
  }
  function highlight(scope, range) {
    if (!range) return;
    var pos = 0, texts = [];
    (function walk(n) {
      if (n.nodeType === 3) { texts.push([n, pos]); pos += n.data.length; return; }
      if (n.nodeType !== 1 || skipNode(n)) return;
      for (var c = n.firstChild; c; c = c.nextSibling) walk(c);
    })(scope);
    texts.forEach(function (x) {
      var t = x[0], a = x[1], b = a + t.data.length;
      var lo = Math.max(a, range[0]), hi = Math.min(b, range[1]);
      if (lo >= hi) return;
      var mid = lo > a ? t.splitText(lo - a) : t;
      if (hi < b) mid.splitText(hi - lo);
      var m = mk('mark', 'cv-hl'); mid.parentNode.insertBefore(m, mid); m.appendChild(mid);
    });
  }
  function claimOf(fid) {
    var sup = supOf(fid);
    var unit = sup.closest('[data-cv-unit]') || sup.closest('.cv-block') || sup.parentElement;
    var shown = unit, scope = unit, kind = unit.tagName.toLowerCase();
    if (kind === 'tr') scope = sup.closest('td, th') || unit;
    else if (unit.classList.contains('sv-src') && unit.closest('figure')) { shown = unit.closest('figure'); kind = 'figure'; } // a chart's source line: the whole chart
    // copy, then mark up the copy: the sentence, the marks
    var range = rangeFor(scope, sup);
    scope.setAttribute('data-cv-scope', ''); sup.setAttribute('data-cv-this', '');
    var copy = shown.cloneNode(true);
    scope.removeAttribute('data-cv-scope'); sup.removeAttribute('data-cv-this');
    var cScope = copy.matches('[data-cv-scope]') ? copy : copy.querySelector('[data-cv-scope]');
    highlight(cScope, range);
    $$('.cv-elinks', copy).forEach(function (e) { e.remove(); });
    $$('sup.cite', copy).forEach(function (s) {
      s.replaceWith(mk('span', 'cv-mk' + (s.hasAttribute('data-cv-this') ? ' is-this' : ''), s.textContent));
    });
    [copy].concat($$('*', copy)).forEach(function (e) { e.removeAttribute('id'); e.removeAttribute('data-cv-scope'); e.removeAttribute('data-cv-unit'); e.removeAttribute('tabindex'); e.removeAttribute('role'); });
    var body = mk('div', 'cv-claim__b cv-claim__b--' + kind);
    if (kind === 'tr') { // a table row: "column: value", with the table's title
      var table = unit.closest('table'), wrap = unit.closest('.bl-table');
      var cap = wrap && wrap.querySelector('.sv-eb');
      var ths = table ? $$('thead th', table).map(function (th) { return th.textContent.trim(); }) : [];
      if (cap) body.appendChild(mk('p', 'cv-row__cap', cap.textContent.trim()));
      var dl = mk('dl', 'cv-row');
      $$(':scope > td, :scope > th', copy).forEach(function (cell, i) {
        var row = mk('div'), dd = mk('dd');
        while (cell.firstChild) dd.appendChild(cell.firstChild);
        row.append(mk('dt', '', ths[i] || ''), dd); dl.appendChild(row);
      });
      body.appendChild(dl);
    } else body.appendChild(copy);
    var claim = mk('div', 'cv-claim');
    claim.append(mk('span', 'ev-k', T.claim), body);
    return claim;
  }
  function fillL2(fid) {
    var tid = factTopic[fid], eb = mk('div', 'cv-l2__eb');
    if (tid) {
      var t = topics[tIndex[tid]];
      eb.append(mk('b', '', t.n), document.createTextNode(' · ' + t.title + ' · ' + T.fact + ' ' + (t.facts.indexOf(fid) + 1) + ' ' + T.of + ' ' + t.facts.length));
    } else eb.append(mk('b', '', T.intro), document.createTextNode(' · ' + T.fact + ' ' + (introFacts.indexOf(fid) + 1) + ' ' + T.of + ' ' + introFacts.length));
    var ids = (supOf(fid).dataset.e || '').split(/\s+/).filter(Boolean);
    var cards = mk('div', 'cv-l2cards'); cards.dataset.n = ids.length;
    ids.forEach(function (x) {
      var c = document.getElementById('ev-' + x);
      if (c) { var k = c.cloneNode(true); k.removeAttribute('id'); cards.appendChild(k); }
    });
    l2in.replaceChildren(eb, claimOf(fid), cards);
  }

  // ---------- moving between states ----------
  function step(to, sp) {
    var from = cur, p;
    if (layer(from) === 0 && layer(to) === 1) p = zoomIn(to.slice(2), sp);
    else if (layer(from) === 1 && layer(to) === 0) p = zoomOut(from.slice(2), sp);
    else if (layer(to) === 2 && parentOf(to) === from) p = factIn(to.slice(2), sp);
    else if (layer(from) === 2 && parentOf(from) === to) p = factOut(from.slice(2), sp);
    else if (layer(from) === 2 && layer(to) === 2) p = factSlide(from.slice(2), to.slice(2), sp);
    else p = Promise.resolve();
    return p.then(function () { cur = to; });
  }
  function chain(k) { var c = []; while (k) { c.unshift(k); k = parentOf(k); } return c; }
  // any two states: up to the common ancestor, then down; several steps run faster
  function go(target, opts) {
    opts = opts || {};
    if (busy || target === cur || !known(target)) return Promise.resolve();
    busy = true;
    var a = chain(cur), b = chain(target), plan = [];
    if (layer(cur) === 2 && layer(target) === 2 && parentOf(cur) === parentOf(target)) plan.push(target);
    else {
      var k = 0; while (k < a.length && k < b.length && a[k] === b[k]) k++;
      for (var i = a.length - 2; i >= k - 1; i--) plan.push(a[i]);
      for (var j = k; j < b.length; j++) plan.push(b[j]);
    }
    var sp = opts.instant || still.matches ? 0.001 : plan.length > 1 ? 0.6 : 1;
    var run = plan.reduce(function (p, s) { return p.then(function () { return step(s, sp); }).then(function () { markSeen(s); if (opts.each) opts.each(s); }); }, Promise.resolve());
    return run.then(function () {
      // off the path by a click (B13): the position jumps there. Going up from a fact keeps the fact as the position (D18)
      if (!opts.path && !isAncestor(cur, seq[pathIdx])) { var i = seq.indexOf(cur); if (i >= 0) pathIdx = i; }
      busy = false; paint();
    }, function (e) { busy = false; paint(); throw e; });
  }
  function up() { var p = parentOf(cur); return p ? go(p) : Promise.resolve(); }
  function isAncestor(a, k) { if (!k) return false; var p = parentOf(k); while (p) { if (p === a) return true; p = parentOf(p); } return false; }
  // where on the path we are: the remembered position while we stand on it or above it, else where we stand
  function idxNow() { return seq[pathIdx] === cur || isAncestor(cur, seq[pathIdx]) ? pathIdx : seq.indexOf(cur); }
  function next() { if (busy) return Promise.resolve(); var i = Math.max(0, idxNow()); if (i >= seq.length - 1) return Promise.resolve(); pathIdx = i + 1; return go(seq[i + 1], { path: true }); }
  function prev() { if (busy) return Promise.resolve(); var i = idxNow(); if (i <= 0) return Promise.resolve(); pathIdx = i - 1; return go(seq[i - 1], { path: true }); }

  // keys (B12): ←/→ walk the path, ↓/↑ scroll, Esc up one level, Home the whole
  function scroller() { return layer(cur) === 2 ? l2 : layer(cur) === 1 ? topics[tIndex[cur.slice(2)]].sec : l0; }
  document.addEventListener('keydown', function (e) {
    if (e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
    if (e.key === 'ArrowRight') { e.preventDefault(); next(); }
    else if (e.key === 'ArrowLeft') { e.preventDefault(); prev(); }
    else if (e.key === 'Escape') { e.preventDefault(); up(); }
    else if (e.key === 'Home') { e.preventDefault(); go('L0'); }
    else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      var sc = scroller();
      if (!sc.contains(document.activeElement)) { e.preventDefault(); sc.scrollBy({ top: e.key === 'ArrowDown' ? 40 : -40 }); }
    }
  });

  // swipes (B12, B15): left = next step, right = previous step. A swipe that starts inside a container that scrolls
  // sideways (a wide table) belongs to that container.
  var SWIPE = { dist: 60, ratio: 1.5, ms: 800 }, t0 = null;
  function sideScroll(el) {
    for (; el && el !== document.body; el = el.parentElement) {
      if (el.scrollWidth > el.clientWidth + 1 && /auto|scroll/.test(getComputedStyle(el).overflowX)) return true;
    }
    return false;
  }
  document.addEventListener('touchstart', function (e) {
    t0 = e.touches.length === 1 && !sideScroll(e.target) ? { x: e.touches[0].clientX, y: e.touches[0].clientY, t: Date.now() } : null;
  }, { passive: true });
  document.addEventListener('touchend', function (e) {
    if (!t0) return;
    var c = e.changedTouches[0], dx = c.clientX - t0.x, dy = c.clientY - t0.y, dt = Date.now() - t0.t; t0 = null;
    if (Math.abs(dx) >= SWIPE.dist && Math.abs(dx) > SWIPE.ratio * Math.abs(dy) && dt <= SWIPE.ms) (dx < 0 ? next : prev)();
  }, { passive: true });

  // ---------- crumbs and buttons ----------
  function label(k) {
    if (k === 'L0') return T.home;
    if (k.charAt(0) === 'T') { var t = topics[tIndex[k.slice(2)]]; return t.n + ' ' + t.title; }
    var fid = k.slice(2), tid = factTopic[fid];
    if (!tid) return T.intro + ' · ' + T.fact + ' ' + (introFacts.indexOf(fid) + 1) + ' ' + T.of + ' ' + introFacts.length;
    var tt = topics[tIndex[tid]]; return T.fact + ' ' + (tt.facts.indexOf(fid) + 1) + ' ' + T.of + ' ' + tt.facts.length;
  }
  function paint() {
    crumb.replaceChildren();
    chain(cur).forEach(function (k, i, c) {
      if (i) crumb.appendChild(mk('span', 'sep', '›'));
      if (i === c.length - 1) crumb.appendChild(mk('b', '', label(k)));
      else { var b = mk('button', '', label(k)); b.type = 'button'; b.addEventListener('click', function () { go(k); }); crumb.appendChild(b); }
    });
    bUp.disabled = bHome.disabled = cur === 'L0';
    // the bottom bar says where the previous and next steps go (B12)
    var i = idxNow(), last = seq.length - 1;
    pos.textContent = i < 0 ? T.off : i === 0 || i === last ? T.home : i + ' ' + T.of + ' ' + (last - 1);
    var ni = i < 0 ? 1 : i + 1, pi = i - 1;
    bNext.disabled = ni > last; bPrev.disabled = pi < 0;
    bNext.lastChild.previousSibling.textContent = bNext.disabled ? T.next : T.next + T.colon + (ni === last ? T.end : label(seq[ni]));
    bPrev.lastChild.textContent = bPrev.disabled ? T.prev : T.prev + T.colon + label(seq[pi]);
    bNext.setAttribute('aria-label', bNext.lastChild.previousSibling.textContent); bPrev.setAttribute('aria-label', bPrev.lastChild.textContent);
    // seen marks on layer 0 and layer 1 (B10)
    topics.forEach(function (t, k) {
      var n = nodes[k], sf = t.facts.filter(function (f) { return seen.has('F:' + f); }).length;
      n.classList.toggle('is-seen', seen.has('T:' + t.id));
      n.querySelector('.cv-node__seen').textContent = T.seen + ' ' + sf + ' ' + T.of + ' ' + t.facts.length;
      n.classList.toggle('is-next', cur === 'L0' && seq[ni] === 'T:' + t.id);
      $$('.cv-subc', t.sec).forEach(function (b) {
        var fs = $$('sup.cite[data-fact]', document.getElementById(b.dataset.sub)).map(function (x) { return x.dataset.fact; });
        var kk = fs.filter(function (f) { return seen.has('F:' + f); }).length;
        b.classList.toggle('is-seen', fs.length > 0 && kk === fs.length);
        b.querySelector('.cv-subc__c').textContent = T.subFacts(fs.length, kk);
      });
    });
    $$('sup.cite[data-fact]', main).forEach(function (x) { x.classList.toggle('is-seen', seen.has('F:' + x.dataset.fact)); });
    main.dataset.cvLayer = layer(cur);
    var tid = topicOf(cur);
    if (tid) main.dataset.cvTopic = tid; else delete main.dataset.cvTopic; // AC3 reads data-cv-topic: the H2 id the switch carries (B4, F5)
    main.dispatchEvent(new CustomEvent('cv:change', { detail: { state: cur, layer: layer(cur), topic: tid } }));
  }

  // a link to /map#<topic id> or /map#fact-<n> opens that topic or fact (B4's way in)
  function fromHash() {
    var h = decodeURIComponent(location.hash.slice(1));
    if (!h) return null;
    if (h in tIndex) return 'T:' + h;
    var m = /^fact-(\d+)$/.exec(h); if (m && m[1] in factTopic) return 'F:' + m[1];
    return null;
  }

  paint();
  html.classList.add('cv-ready');
  window.cvReady = true;
  var start = fromHash();
  if (start) go(start, { instant: true });

  // for the screenshots and measurements (evidence), not used by the page itself
  window.cv = {
    go: go, up: up, home: function () { return go('L0'); },
    next: next, prev: prev, seq: seq,
    get cur() { return cur; }, get busy() { return busy; }, get pathIdx() { return pathIdx; }, frames: frames,
    seen: function () { return Array.from(seen); }, resetSeen: function () { seen = new Set(); try { localStorage.removeItem(KEY); } catch (e) {} paint(); },
    topics: topics.map(function (t) { return { id: t.id, facts: t.facts.slice() }; }), introFacts: introFacts
  };
})();

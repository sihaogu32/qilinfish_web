/* qilinfish.js — small client-side helpers for Thymeleaf views.
   Naming convention follows project rule: function args prefixed with __. */

(function () {
  'use strict';

  /**
   * Page text this script writes itself, in both languages. The page sets <html lang="en"> under /en
   * (LangModelAdvice), so the language is read from there; anything else is Chinese.
   */
  var TEXT = {
    zh: {
      contactError: '請檢查標出的欄位。',   // the same sentence as contact.status.error
      sending: '寄送中…'
    },
    en: {
      contactError: 'Please check the marked fields.',
      sending: 'Sending…'
    }
  };
  var T = TEXT[(document.documentElement.lang || '').slice(0, 2) === 'en' ? 'en' : 'zh'];

  /** Reveal-on-scroll for elements tagged with [data-reveal]. */
  function initReveal() {
    var nodes = document.querySelectorAll('[data-reveal]');
    // article page (ui-redesign D6): with reduced motion every block shows at once, and bar charts are drawn full
    var article = document.querySelector('.qf-page > article.bl-post');
    if (article && window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      var page = article.parentElement;
      page.querySelectorAll('[data-reveal]').forEach(function (n) { n.classList.add('is-revealed'); });
      page.querySelectorAll('[data-sv-grow]').forEach(function (n) { n.classList.add('is-grown'); });
      nodes = Array.prototype.filter.call(nodes, function (n) { return !page.contains(n); });
    }
    if (!('IntersectionObserver' in window)) {
      nodes.forEach(function (n) { n.classList.add('is-revealed'); });
      return;
    }
    var io = new IntersectionObserver(function (__entries) {
      __entries.forEach(function (e) {
        if (e.isIntersecting) {
          e.target.classList.add('is-revealed');
          io.unobserve(e.target);
        }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -40px 0px' });
    nodes.forEach(function (n) { io.observe(n); });
  }

  /** Wraps every visible character of __el in a .tw-char span, keeping the
      element's own markup (phrase spans, spaces) so the line breaks stay put. */
  function splitChars(__el) {
    var chars = [];
    var walker = document.createTreeWalker(__el, NodeFilter.SHOW_TEXT);
    var texts = [];
    while (walker.nextNode()) texts.push(walker.currentNode);
    texts.forEach(function (t) {
      var frag = document.createDocumentFragment();
      Array.from(t.nodeValue).forEach(function (ch) {
        if (/\s/.test(ch)) { frag.appendChild(document.createTextNode(ch)); return; }
        var span = document.createElement('span');
        span.className = 'tw-char';
        span.textContent = ch;
        frag.appendChild(span);
        chars.push(span);
      });
      t.parentNode.replaceChild(frag, t);
    });
    return chars;
  }

  /** Types out a [data-typewriter] element's own text once, when it scrolls into view.
      The text keeps its space while hidden, so nothing below it moves. */
  function typeOnce(__el) {
    var chars = splitChars(__el);
    if (!chars.length) return;
    __el.classList.add('is-typing');
    // 50–100 ms a character; text longer than 62 characters (the Chinese WHAT sentence) types faster, so English
    // takes about as long as Chinese
    var step = Math.min(50, 3100 / chars.length);
    var i = 0;
    (function tick() {
      if (i > 0) chars[i - 1].classList.remove('is-caret');
      chars[i].classList.add('is-on', 'is-caret');
      i++;
      if (i < chars.length) setTimeout(tick, step + Math.random() * step);
      else setTimeout(function () { chars[i - 1].classList.remove('is-caret'); }, step);   // nothing is being typed any more
    })();
  }

  function initTypewriter() {
    var nodes = document.querySelectorAll('[data-typewriter]');
    if (!nodes.length) return;
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    if (!('IntersectionObserver' in window)) return;
    var io = new IntersectionObserver(function (__entries) {
      __entries.forEach(function (e) {
        if (e.isIntersecting) { io.unobserve(e.target); typeOnce(e.target); }
      });
    }, { threshold: 0.6 });
    nodes.forEach(function (n) { io.observe(n); });
  }

  /** Simple front-end form validation for the contact form. */
  function initContactForm() {
    var form = document.querySelector('[data-contact-form]');
    if (!form) return;
    var statusEl = form.querySelector('[data-form-status]');
    var btn = form.querySelector('button[type="submit"]'), label = btn.querySelector('span'), text = label.textContent;

    form.addEventListener('submit', function (e) {
      var first = null;   // the first wrong field gets the focus
      form.querySelectorAll('.qf-field').forEach(function (f) {
        var input = f.querySelector('input, textarea');
        if (!input) return;
        var v = (input.value || '').trim();
        var bad = (input.required && !v) || (input.type === 'email' && !!v && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v));
        var err = f.querySelector('.qf-field__err');
        f.classList.toggle('is-invalid', bad);
        if (bad) {
          first = first || input;
          input.setAttribute('aria-invalid', 'true');
          if (err) input.setAttribute('aria-describedby', err.id);
        } else {
          input.removeAttribute('aria-invalid');
          input.removeAttribute('aria-describedby');
        }
      });
      if (first) {
        e.preventDefault();
        first.focus();
        if (statusEl) {
          statusEl.className = 'qf-form-status err';
          statusEl.textContent = T.contactError;
        }
        return;
      }
      // interface-polish behaviour 28: one press, one message. The button comes back when the browser shows this page again (Back)
      btn.disabled = true;
      label.textContent = T.sending;
    });
    window.addEventListener('pageshow', function () { btn.disabled = false; label.textContent = text; });
  }

  /** Lang switcher — the links already point at the other language; remember the pick so "/" opens it next time. */
  function initLangSwitcher() {
    document.querySelectorAll('[data-lang]').forEach(function (link) {
      link.addEventListener('click', function () {
        document.cookie = 'qf_lang=' + link.getAttribute('data-lang') + '; path=/; max-age=31536000; samesite=lax';
      });
    });
  }

  /** Run __fn once when __el scrolls into view (immediately without IntersectionObserver). */
  function whenSeen(__el, __threshold, __fn) {
    if (!('IntersectionObserver' in window)) { __fn(); return; }
    var io = new IntersectionObserver(function (__entries) {
      if (__entries[0].isIntersecting) { io.disconnect(); __fn(); }
    }, { threshold: __threshold });
    io.observe(__el);
  }

  /** Survey figures. */
  function initSurveyVisuals() {
    document.querySelectorAll('[data-sv-grow]').forEach(function (el) {
      whenSeen(el, 0.3, function () { el.classList.add('is-grown'); });
    });

    // looping clips play only while on screen; reduced motion keeps the poster still
    var clips = document.querySelectorAll('video[data-sv-play]');
    var still = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (clips.length && !still && 'IntersectionObserver' in window) {
      var vio = new IntersectionObserver(function (__entries) {
        __entries.forEach(function (e) {
          if (e.isIntersecting) {
            var p = e.target.play();
            if (p && p.catch) p.catch(function () {});
          } else {
            e.target.pause();
          }
        });
      }, { threshold: 0.25 });
      clips.forEach(function (v) { vio.observe(v); });
    }
  }

  /**
   * article-evidence B9–B13: inside every [data-ev-marks] box (an article), a click on any [n]
   * of an evidence mark (sup.cite[data-e]) opens one panel right under its passage (paragraph, list item or table)
   * with every piece of evidence the mark points at, in data-e order, copied from <template data-ev-src="E…">.
   * One panel at a time; the same mark again closes it; Enter and Space work on a focused [n] (D7).
   * Without JavaScript the [n] links keep going to the reference list (B13).
   */
  /**
   * sentence-markers D5, D7: a sentence mark (data-q="E25-S9 E34-S40") cites sentences, not whole pieces of evidence.
   * Returns { E25: [9], E34: [40] }, or null for a mark without data-q (then the panel shows every line, as before).
   */
  function citedSentences(__mark) {
    if (!__mark.hasAttribute('data-q')) return null;
    var out = {};
    __mark.getAttribute('data-q').trim().split(/\s+/).forEach(function (q) {
      var m = /^(E\d+)-S(\d+)$/.exec(q);
      if (m) (out[m[1]] = out[m[1]] || []).push(+m[2]);
    });
    return out;
  }

  /** A quote line's data-s ("S9" or "S39–S41") is cited when a cited number is that sentence or inside the range (D7). */
  function lineCited(__s, __nums) {
    var m = /^S(\d+)(?:\s*[–-]\s*S?(\d+))?$/.exec((__s || '').trim());
    if (!m) return false;
    var lo = +m[1], hi = m[2] ? +m[2] : lo;
    return __nums.some(function (n) { return n >= lo && n <= hi; });
  }

  function initEvidenceMarks() {
    document.querySelectorAll('[data-ev-marks]').forEach(function (box, k) {
      var store = {};
      box.querySelectorAll('template[data-ev-src]').forEach(function (t) { store[t.getAttribute('data-ev-src')] = t; });
      var panelId = 'ev-panel-' + (k + 1);
      var open = null;   // { mark, panel }

      // where the panel goes: under the table, at the end of a list item, or right after the paragraph
      function place(__mark, __panel) {
        var table = __mark.closest('table');
        if (table) { var t = table.closest('.bl-table') || table; t.after(__panel); return; }
        var li = __mark.closest('li');
        if (li && box.contains(li)) { li.appendChild(__panel); return; }
        var p = __mark.closest('p, blockquote, dd, figcaption') || __mark.parentElement;
        p.after(__panel);
      }

      function setLinks(__mark, __on) {
        __mark.classList.toggle('is-open', __on);
        __mark.querySelectorAll('a').forEach(function (a) {
          a.setAttribute('aria-expanded', __on ? 'true' : 'false');
          if (__on) a.setAttribute('aria-controls', panelId); else a.removeAttribute('aria-controls');
        });
      }

      function close() {
        if (!open) return;
        setLinks(open.mark, false);
        open.panel.remove();
        open = null;
      }

      function toggle(__mark, __link) {
        var same = open && open.mark === __mark;
        // keep the clicked mark where it is on screen when a panel above it closes
        var top = __mark.getBoundingClientRect().top;
        close();
        if (!same) {
          var panel = document.createElement('div');
          panel.className = 'ev-panel';
          panel.id = panelId;
          panel.setAttribute('role', 'region');
          panel.setAttribute('aria-label', box.getAttribute('data-ev-marks') || '');
          // the app's product page (ui-redesign D5): the panel says which E numbers the [n] stand for, "[14]＝E28 E31"
          if (box.hasAttribute('data-ev-head')) {
            var head = document.createElement('p');
            head.className = 'ev-head';
            head.textContent = Array.prototype.map.call(__mark.querySelectorAll('a'), function (a) { return a.textContent.trim(); }).join(' ')
              + '＝' + __mark.getAttribute('data-e').trim().split(/\s+/).join(' ');
            panel.appendChild(head);
          }
          var cited = citedSentences(__mark);
          __mark.getAttribute('data-e').trim().split(/\s+/).forEach(function (id) {
            if (!store[id]) return;
            var piece = store[id].content.cloneNode(true);
            if (cited) {
              piece.querySelectorAll('.ev-q p[data-s]').forEach(function (p) {
                if (!lineCited(p.getAttribute('data-s'), cited[id] || [])) p.remove();
              });
            }
            panel.appendChild(piece);
          });
          place(__mark, panel);
          setLinks(__mark, true);
          open = { mark: __mark, panel: panel, link: __link || __mark.querySelector('a') };
        }
        var moved = __mark.getBoundingClientRect().top - top;
        if (Math.abs(moved) > 1) window.scrollBy(0, moved);
      }

      box.querySelectorAll('sup.cite[data-e]').forEach(function (mark) {
        mark.querySelectorAll('a').forEach(function (a) {
          a.setAttribute('aria-expanded', 'false');
          a.addEventListener('click', function (__e) { __e.preventDefault(); toggle(mark, a); });
          a.addEventListener('keydown', function (__e) {
            if (__e.key === ' ') { __e.preventDefault(); toggle(mark, a); }   // Enter already clicks a link
          });
        });
      });

      // ui-redesign D2: same as the app's ev.js, Esc closes the open panel and focus goes back to the [n] that opened it
      document.addEventListener('keydown', function (__e) {
        if (__e.key !== 'Escape' || !open) return;
        var link = open.link;
        close();
        if (link) link.focus();
      });
    });
  }

  /**
   * article-canvas B4: the view switch ([data-cv-switch]) carries the reader's place, to H2 level. Its link is the other
   * view's URL from the server; right before it is followed, this adds "#<h2 id>":
   * - linear page: the last H2 whose top is above the reading line (the H2's scroll-margin-top, so a jump from the canvas
   *   page lands exactly on that line). Above every H2, or under the references (h2#refs, not a topic circle, P2): no #.
   * - canvas page: main[data-cv-topic], which canvas.js sets on layer 1 and 2 (the H2 id) and removes on layer 0 (F5);
   *   without it, no # (layer 0 goes to the top of the linear page, B4).
   * Nothing is remembered between pages (B5).
   */
  function initViewSwitch() {
    var sw = document.querySelector('[data-cv-switch]');
    var go = sw && sw.querySelector('a[data-cv-to]');
    if (!go) return;
    var base = go.getAttribute('href');

    // the id of the last of __els whose top is above the reading line (its scroll-margin-top); "" when above them all
    function lastAbove(__els, __idOf) {
      var at = '';
      __els.forEach(function (el) {
        var line = parseFloat(getComputedStyle(el).scrollMarginTop) || 0;
        if (el.getBoundingClientRect().top <= line + 1) at = __idOf(el);
      });
      return at;
    }

    function linearPlace() {
      var at = lastAbove(document.querySelectorAll('article.bl-post h2[id]'), function (h) { return h.id; });
      return at === 'refs' ? '' : at;
    }

    // the canvas (canvas.js) keeps the topic circle of layer 1 or 2 in main[data-cv-topic] and removes it on layer 0
    function mapPlace() {
      var page = document.querySelector('main.cv-page');
      return (page && page.getAttribute('data-cv-topic')) || '';
    }

    function aim() {
      var at = sw.getAttribute('data-cv-switch') === 'map' ? mapPlace() : linearPlace();
      go.setAttribute('href', base + (at ? '#' + encodeURIComponent(at) : ''));
    }
    ['pointerdown', 'focus', 'click', 'mouseenter'].forEach(function (ev) { go.addEventListener(ev, aim); });
  }

  /**
   * ui-redesign D9, D17, B10: on a page whose <html> has data-reader (the article app adds it; the site does not),
   * the H2s of the article become a contents list and a reading-progress bar shows at the top.
   * 1124px and wider: the list is fixed at the left edge once the header has scrolled away (CSS makes wide blocks
   * narrower so they never run under it). Narrower: the list is a closed "本篇章節" box at the start of the article.
   */
  function initReader() {
    if (!document.documentElement.hasAttribute('data-reader')) return;
    var prose = document.querySelector('.qf-page > article.bl-post .bl-prose');
    if (!prose) return;
    var hs = Array.prototype.slice.call(prose.querySelectorAll(':scope > h2'));
    if (!hs.length) return;
    var en = (document.documentElement.lang || '').slice(0, 2) === 'en';
    var label = en ? 'Contents' : '本篇章節';
    hs.forEach(function (h, i) { if (!h.id) h.id = 'sec-' + (i + 1); });

    function list() {
      var ol = document.createElement('ol');
      hs.forEach(function (h) {
        var li = document.createElement('li');
        var a = document.createElement('a');
        a.href = '#' + h.id;
        a.textContent = h.textContent.trim();
        li.appendChild(a);
        ol.appendChild(li);
      });
      return ol;
    }
    var side = document.createElement('nav');
    side.className = 'qf-toc qf-toc--side';
    side.setAttribute('aria-label', label);
    var title = document.createElement('p');
    title.className = 'qf-toc__h';
    title.textContent = label;
    side.appendChild(title);
    side.appendChild(list());
    document.body.appendChild(side);

    var inline = document.createElement('details');
    inline.className = 'qf-toc qf-toc--inline';
    var summary = document.createElement('summary');
    summary.textContent = label + (en ? ' (' + hs.length + ')' : '（' + hs.length + '）');
    inline.appendChild(summary);
    inline.appendChild(list());
    var tldr = prose.querySelector(':scope > .bl-tldr');
    if (tldr) tldr.after(inline); else prose.prepend(inline);

    var bar = document.createElement('div');
    bar.className = 'qf-progress';
    bar.setAttribute('aria-hidden', 'true');
    bar.appendChild(document.createElement('i'));
    document.body.appendChild(bar);

    var hero = document.querySelector('.qf-page > .ab-hero');
    var refs = prose.querySelector(':scope > h2#refs');
    var links = Array.prototype.slice.call(document.querySelectorAll('.qf-toc a'));
    function onScroll() {
      var y = window.scrollY, vh = window.innerHeight;
      // progress: from the top of the column to the references (the whole column when there are none)
      var start = prose.getBoundingClientRect().top + y;
      var end = (refs ? refs.getBoundingClientRect().top + y : start + prose.offsetHeight) - vh * 0.6;
      var p = Math.max(0, Math.min(1, (y - start + vh * 0.4) / Math.max(1, end - start + vh * 0.4)));
      bar.style.setProperty('--p', p.toFixed(4));
      side.classList.toggle('is-on', !hero || hero.getBoundingClientRect().bottom < 80);
      var cur = null;
      hs.forEach(function (h) { if (h.getBoundingClientRect().top < vh * 0.3) cur = h; });
      links.forEach(function (a) {
        if (cur && a.getAttribute('href') === '#' + cur.id) a.setAttribute('aria-current', 'true');
        else a.removeAttribute('aria-current');
      });
    }
    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('resize', onScroll);
    onScroll();
  }

  /**
   * landing-page B3, B4, B6: each [data-pc-lz] demo on the product page. The rows are links to their panels, so without
   * JavaScript every panel shows and a row jumps to its panel; here each row gets role="button" and aria-pressed, Enter
   * (the link's own click) and Space choose it, and only the chosen row's panel shows. In compare mode
   * ([data-pc-compare], the Data zone) every panel stays and the chosen one gets is-on. The first row starts chosen.
   */
  function initLandingDemos() {
    document.querySelectorAll('[data-pc-lz]').forEach(function (box) {
      var rows = Array.prototype.slice.call(box.querySelectorAll('[data-pc-row]'));
      var panels = Array.prototype.slice.call(box.querySelectorAll('[data-pc-panel]'));
      if (!rows.length) return;
      var compare = box.hasAttribute('data-pc-compare');
      function pick(row) {
        rows.forEach(function (r) { r.setAttribute('aria-pressed', r === row ? 'true' : 'false'); });
        panels.forEach(function (p) {
          var on = p.id === row.getAttribute('aria-controls');
          if (compare) p.classList.toggle('is-on', on); else p.hidden = !on;
        });
      }
      rows.forEach(function (r) {
        r.setAttribute('role', 'button');
        r.setAttribute('tabindex', '0');   // Safari's Tab skips plain links
        r.addEventListener('click', function (e) { e.preventDefault(); pick(r); });
        r.addEventListener('keydown', function (e) { if (e.key === ' ') { e.preventDefault(); pick(r); } });
      });
      box.classList.add('is-live');
      pick(rows[0]);
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    initReader();
    initReveal();
    initTypewriter();
    initContactForm();
    initSurveyVisuals();
    initEvidenceMarks();
    initLangSwitcher();
    initViewSwitch();
    initLandingDemos();
    window.qfShown = true;   // the <head> script takes html.js off again when this is not set
  });
})();

/* qilinfish.js — small client-side helpers for Thymeleaf views.
   Naming convention follows project rule: function args prefixed with __. */

(function () {
  'use strict';

  /**
   * Page text this script writes itself, in both languages. The page sets <html lang="en"> under /en
   * (LangModelAdvice), so the language is read from there; anything else is Chinese.
   * The survey messages below once matched i18n/survey*.properties (SurveyController). Those server files were removed
   * with the surveys (qilinfish_web 97cf337, 2026-12-17); the survey code here is unused and not cleaned yet (qilinfish_web docs/tracking.md TR180).
   */
  var TEXT = {
    zh: {
      contactError: '> error: 請檢查必填欄位 / please review the highlighted fields',
      amountInvalid: '> 金額只能填數字（不加幣別），例如 500 或 1,200.5。',
      amountTooLong: '> 金額最多 16 位數。',
      payRequired: '> 請填金額範圍，或選「不會付費」「不知道」。',
      payPartial: '> 最低和最高都要填；如果是固定金額，兩格填一樣。',
      payRange: '> 最高金額不可小於最低金額。',
      surveyError: '> 還有必填的題目沒填，請看標紅的地方。',
      picked: '● 已選',
      pick: '選這個',
      partVerify: '最近一次，您確認 AI 產出的那一次',
      partExplain: '最近一次，有人問您「這是怎麼來的」',
      partInventory: '最近一次，您需要弄清楚舊系統的那一次',
      partOther: '最近一次，您需要處理的那一件事',
      partNone: '如果都沒遇過，也請告訴我們',
      countUnit: ' 字',
      countHint: ' · 幾句話就好',
      // article-app survey: once the same wording as i18n/survey_content.properties (removed in 97cf337; TR180)
      hoursInvalid: '> 時數只能填數字，例如 2 或 1.5。',
      blindRequired: '> 請填一個金額，或選「不會付費」「不知道」。'
    },
    en: {
      contactError: '> error: please review the highlighted fields',
      amountInvalid: '> Amounts must be numbers only (no currency), e.g. 500 or 1,200.5.',
      amountTooLong: '> Amounts can have at most 16 digits.',
      payRequired: '> Please fill in a range, or pick "Would not pay" or "Don\'t know".',
      payPartial: '> Both minimum and maximum are needed; for a fixed amount, fill in the same number in both.',
      payRange: '> The maximum cannot be less than the minimum.',
      surveyError: '> Some required questions are still unanswered. Please check the ones marked in red.',
      picked: '● Picked',
      pick: 'Pick this',
      partVerify: 'The last time you checked AI output',
      partExplain: 'The last time someone asked you "where did this come from?"',
      partInventory: 'The last time you had to work out a legacy system',
      partOther: 'The last time you had to deal with one of these',
      partNone: 'If it never happened to you, please tell us too',
      countUnit: ' characters',
      countHint: ' · a few sentences is enough',
      hoursInvalid: '> Hours must be a number, e.g. 2 or 1.5.',
      blindRequired: '> Please enter an amount, or pick "Would not pay" or "Don\'t know".'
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

    form.addEventListener('submit', function (e) {
      var ok = true;
      form.querySelectorAll('.qf-field').forEach(function (f) {
        f.classList.remove('is-invalid');
        var input = f.querySelector('input, textarea');
        if (!input) return;
        var v = (input.value || '').trim();
        if (input.required && !v) { f.classList.add('is-invalid'); ok = false; return; }
        if (input.type === 'email' && v && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v)) {
          f.classList.add('is-invalid'); ok = false;
        }
      });
      if (!ok) {
        e.preventDefault();
        if (statusEl) {
          statusEl.className = 'qf-form-status err';
          statusEl.textContent = T.contactError;
        }
      }
    });
  }

  /** Lang switcher — the links already point at the other language; remember the pick so "/" opens it next time. */
  function initLangSwitcher() {
    document.querySelectorAll('[data-lang]').forEach(function (link) {
      link.addEventListener('click', function () {
        document.cookie = 'qf_lang=' + link.getAttribute('data-lang') + '; path=/; max-age=31536000; samesite=lax';
      });
    });
  }

  /**
   * Amount field check: '' when fine, otherwise the message to show.
   * A picked choice ("none", "unknown") stands in for the amounts. Filled boxes must be plain numbers;
   * a required field needs every box, and with two boxes the second (max) must not be below the first (min).
   */
  /**
   * An amount as the removed SurveyFormModel.plainUsd read it (97cf337; TR180): full-width digits, comma and point
   * become half-width, then commas and spaces are dropped.
   */
  function plainAmount(__v) {
    return __v.replace(/[０-９，．]/g, function (c) { return String.fromCharCode(c.charCodeAt(0) - 0xFEE0); })
              .replace(/[,\s]/g, '');
  }

  function amountError(__field) {
    if (__field.querySelector('input[type="radio"]:checked')) return '';
    var vals = Array.prototype.map.call(__field.querySelectorAll('[data-amount]'), function (b) { return plainAmount(b.value); });
    var filled = vals.filter(Boolean);
    if (filled.some(function (v) { return !/^\d+(\.\d+)?$/.test(v); })) return T.amountInvalid;
    // the limit counts digits only, so commas never push an amount over it
    if (filled.some(function (v) { return v.replace('.', '').length > 16; })) return T.amountTooLong;
    if (!__field.hasAttribute('data-required')) return '';
    if (!filled.length) return T.payRequired;
    if (filled.length < vals.length) return T.payPartial;
    if (vals.length > 1 && compareDecimal(vals[1], vals[0]) < 0) return T.payRange;
    return '';
  }

  /**
   * Compares two plain decimal strings ("1200.5") without going through Number, so long amounts keep
   * every digit, same as the server's BigDecimal. Returns <0, 0 or >0.
   */
  function compareDecimal(__a, __b) {
    function parts(__s) {
      var p = __s.split('.');
      return [p[0].replace(/^0+/, ''), (p[1] || '').replace(/0+$/, '')];
    }
    var a = parts(__a), b = parts(__b);
    if (a[0].length !== b[0].length) return a[0].length - b[0].length;
    var n = Math.max(a[1].length, b[1].length);
    var x = a[0] + a[1].padEnd(n, '0'), y = b[0] + b[1].padEnd(n, '0');
    return x < y ? -1 : (x > y ? 1 : 0);
  }

  /** An email or a phone number; shared by the submit check and the section index ticks. */
  function isValidContact(__v) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(__v) || /^\+?[0-9()\-\s#]{7,24}$/.test(__v);
  }

  /** Survey form: show the branch that matches the answers, validate visible required fields. */
  function initSurveyForm() {
    var form = document.querySelector('[data-survey-form]');
    if (!form) return;
    var statusEl = form.querySelector('[data-form-status]');

    function checkedValue(__name) {
      var el = form.querySelector('input[name="' + __name + '"]:checked');
      return el ? el.value : '';
    }

    function syncBranches() {
      var situation = checkedValue('situation');
      form.querySelectorAll('[data-branch]').forEach(function (b) {
        var want = b.getAttribute('data-branch');
        b.hidden = !situation || (want === 'none' ? situation !== 'none' : situation === 'none');
      });
      // "name=value" shows on that answer, "name!=value" on any other answer (including none yet)
      form.querySelectorAll('[data-show-if]').forEach(function (b) {
        var rule = b.getAttribute('data-show-if').match(/^(\w+)(!?=)(.*)$/);
        var same = checkedValue(rule[1]) === rule[3];
        b.hidden = rule[2] === '=' ? !same : same;
      });
    }

    function clearMark(__e) {
      var f = __e.target.closest('.qf-field');
      if (f) f.classList.remove('is-invalid');
    }

    // typing in the "other" box picks "other", since the box lives inside that choice
    form.querySelectorAll('[data-other-text]').forEach(function (t) {
      function pickOther() {
        var radio = t.closest('.qf-choice').querySelector('input[type="radio"]');
        if (radio.checked) return;
        radio.checked = true;
        radio.dispatchEvent(new Event('change', { bubbles: true }));
      }
      // not on focus: tabbing through the box must not change the answer
      ['click', 'input'].forEach(function (__type) { t.addEventListener(__type, pickOther); });
    });
    // an amount and the "no amount" choices answer the same question, so one clears the other
    form.querySelectorAll('.qf-field[data-amounts]').forEach(function (f) {
      var boxes = f.querySelectorAll('[data-amount]');
      var radios = f.querySelectorAll('input[type="radio"]');
      boxes.forEach(function (b) {
        b.addEventListener('input', function () {
          // only blanks or commas is not an amount yet, so the picked choice stays
          if (plainAmount(b.value)) radios.forEach(function (r) { r.checked = false; });
        });
      });
      radios.forEach(function (r) {
        r.addEventListener('change', function () {
          if (r.checked) boxes.forEach(function (b) { b.value = ''; });
        });
      });
    });
    form.addEventListener('change', syncBranches);
    form.addEventListener('change', clearMark);
    form.addEventListener('input', clearMark);
    syncBranches();
    // run every listener that mirrors the answers (branches, picker cards, index ticks, length hints);
    // the form event never reaches the "other" box, so it cannot pick "other" by itself
    function resyncAll() {
      form.dispatchEvent(new Event('change'));
      form.querySelectorAll('[data-sv-count-text]').forEach(function (t) { t.dispatchEvent(new Event('input')); });
    }
    // going back can refill the answers after this script ran, so mirror them again once the page shows
    window.addEventListener('pageshow', resyncAll);
    if (statusEl && /\b(ok|err)\b/.test(statusEl.className)) {
      statusEl.scrollIntoView({ block: 'center' });
    }

    form.addEventListener('submit', function (e) {
      var ok = true;
      form.querySelectorAll('.qf-field[data-required]').forEach(function (f) {
        f.classList.remove('is-invalid');
        if (f.closest('[hidden]') || f.hasAttribute('data-amounts')) return;
        var radios = f.querySelectorAll('input[type="radio"]');
        if (radios.length) {
          var picked = f.querySelector('input[type="radio"]:checked');
          var other = f.querySelector('[data-other-text]');
          // "other" needs its own words, otherwise the answer says nothing
          if (!picked || (other && picked.value === 'other' && !other.value.trim())) { f.classList.add('is-invalid'); ok = false; }
          return;
        }
        var input = f.querySelector('input, textarea');
        var v = input ? (input.value || '').trim() : '';
        if (!v) { f.classList.add('is-invalid'); ok = false; return; }
        if (input.hasAttribute('data-contact') && !isValidContact(v)) { f.classList.add('is-invalid'); ok = false; }
      });
      // amount fields say which rule failed, so the message is set per field
      form.querySelectorAll('.qf-field[data-amounts]').forEach(function (f) {
        f.classList.remove('is-invalid');
        if (f.closest('[hidden]')) return;
        var msg = amountError(f);
        if (!msg) return;
        f.querySelector('.qf-field__err').textContent = msg;
        f.classList.add('is-invalid');
        ok = false;
      });
      if (!ok) {
        e.preventDefault();
        if (statusEl) {
          statusEl.className = 'qf-form-status err';
          statusEl.textContent = T.surveyError;
        }
        var first = form.querySelector('.qf-field.is-invalid');
        if (first) first.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
    });
  }

  /**
   * Article-app survey (/survey/content, [data-content-survey]). Its own init, not initSurveyForm: that one is tied
   * to the verification survey's situation question. Mirrored the removed SurveyContentController's checks (97cf337; TR180).
   *   data-show-if="name=a|b"  shown while the checked answer of name is a or b (the 7a follow-up)
   *   data-nojs-hint           only for pages without JavaScript (there the follow-up is always shown)
   *   data-exclusive           a checkbox ("none") that unticks the others in its question, and is unticked by them
   *   data-number              optional box that takes a number only (hours)
   *   data-blind               required: one US$ amount, or "would not pay" / "don't know"
   *   data-reveal-block        the real price questions: hidden until the blind price is answered and "Next"
   *                            ([data-blind-next]) is pressed; then the blind price locks, its note shows and
   *                            [data-blind-locked] becomes 1 (D26, D33). Without JavaScript everything shows at once.
   */
  function initContentSurvey() {
    var form = document.querySelector('[data-content-survey]');
    if (!form) return;
    var statusEl = form.querySelector('[data-form-status]');

    function checkedValue(__name) {
      var el = form.querySelector('input[name="' + __name + '"]:checked');
      return el ? el.value : '';
    }

    function syncShowIf() {
      form.querySelectorAll('[data-show-if]').forEach(function (b) {
        var rule = b.getAttribute('data-show-if').match(/^(\w+)=(.*)$/);
        b.hidden = rule[2].split('|').indexOf(checkedValue(rule[1])) < 0;
      });
    }
    form.querySelectorAll('[data-nojs-hint]').forEach(function (h) { h.hidden = true; });

    // typing in an "other" box ticks or picks "other", since the box lives inside that choice
    form.querySelectorAll('[data-other-text]').forEach(function (t) {
      function pickOther() {
        var box = t.closest('.qf-choice').querySelector('input[type="radio"], input[type="checkbox"]');
        if (box.checked) return;
        box.checked = true;
        box.dispatchEvent(new Event('change', { bubbles: true }));
      }
      // not on focus: tabbing through the box must not change the answer
      ['click', 'input'].forEach(function (__type) { t.addEventListener(__type, pickOther); });
    });

    // "none" and a tool cannot both be ticked (D39)
    form.querySelectorAll('input[type="checkbox"][data-exclusive]').forEach(function (none) {
      var others = Array.prototype.filter.call(
        form.querySelectorAll('input[type="checkbox"][name="' + none.name + '"]'), function (__c) { return __c !== none; });
      none.addEventListener('change', function () {
        if (none.checked) others.forEach(function (__c) { __c.checked = false; });
      });
      others.forEach(function (__c) {
        __c.addEventListener('change', function () { if (__c.checked) none.checked = false; });
      });
    });

    // the amount and the "no amount" choices answer the same question, so one clears the other
    form.querySelectorAll('.qf-field[data-blind]').forEach(function (f) {
      var box = f.querySelector('[data-amount]');
      var radios = f.querySelectorAll('input[type="radio"]');
      box.addEventListener('input', function () {
        if (plainAmount(box.value)) radios.forEach(function (r) { r.checked = false; });
      });
      radios.forEach(function (r) {
        r.addEventListener('change', function () { if (r.checked) box.value = ''; });
      });
    });

    function clearMark(__e) {
      var f = __e.target.closest('.qf-field');
      if (f) f.classList.remove('is-invalid');
    }

    // blind price first, the real price only after "Next"; once shown, the blind answer cannot change
    var blind = form.querySelector('.qf-field[data-blind]');
    var reveal = form.querySelector('[data-reveal-block]');
    var next = form.querySelector('[data-blind-next]');
    var lockedBox = form.querySelector('[data-blind-locked]');
    function isRevealed() { return !reveal || !reveal.hidden; }
    function lockBlind() {
      blind.classList.add('is-locked');
      var box = blind.querySelector('[data-amount]');
      box.readOnly = true;
      box.setAttribute('aria-readonly', 'true');
      // the picked option still has to be sent, so only the others are switched off
      blind.querySelectorAll('input[type="radio"]').forEach(function (r) { if (!r.checked) r.disabled = true; });
      blind.querySelector('[data-blind-note]').hidden = false;
      reveal.hidden = false;
      next.hidden = true;
      lockedBox.value = '1';
    }
    function pressNext() {
      var msg = blindError(blind);
      if (msg) {
        blind.querySelector('.qf-field__err').textContent = msg;
        blind.classList.add('is-invalid');
        blind.scrollIntoView({ behavior: 'smooth', block: 'center' });
        return false;
      }
      lockBlind();
      return true;
    }
    if (blind && reveal && next && lockedBox) {
      // a page sent back by the server (e.g. a missing name) already went past "Next"
      if (lockedBox.value === '1') { lockBlind(); } else { reveal.hidden = true; next.hidden = false; }
      next.addEventListener('click', function () {
        if (pressNext()) reveal.querySelector('input').focus();
      });
      window.addEventListener('pageshow', function () { if (lockedBox.value === '1' && !blind.classList.contains('is-locked')) lockBlind(); });
    }

    form.addEventListener('change', syncShowIf);
    form.addEventListener('change', clearMark);
    form.addEventListener('input', clearMark);
    syncShowIf();
    // going back can refill the answers after this script ran
    window.addEventListener('pageshow', syncShowIf);
    if (statusEl && /\b(ok|err)\b/.test(statusEl.className)) {
      statusEl.scrollIntoView({ block: 'center' });
    }

    /** '' when the blind price is answered, otherwise the message (same order as the removed SurveyContentController.checkBlind; 97cf337, TR180). */
    function blindError(__field) {
      if (__field.querySelector('input[type="radio"]:checked')) return '';
      var v = plainAmount(__field.querySelector('[data-amount]').value);
      if (!v) return T.blindRequired;
      if (!/^\d+(\.\d+)?$/.test(v)) return T.amountInvalid;
      if (v.replace('.', '').length > 16) return T.amountTooLong;
      return '';
    }

    form.addEventListener('submit', function (e) {
      // sending before "Next" counts as pressing it: the real price shows (or the blind price is pointed out)
      if (!isRevealed() && !pressNext()) { e.preventDefault(); return; }
      var ok = true;
      function mark(__f) { __f.classList.add('is-invalid'); ok = false; }
      form.querySelectorAll('.qf-field').forEach(function (f) {
        f.classList.remove('is-invalid');
        if (f.closest('[hidden]')) return;
        if (f.hasAttribute('data-blind')) {
          var msg = blindError(f);
          if (msg) { f.querySelector('.qf-field__err').textContent = msg; mark(f); }
          return;
        }
        if (f.hasAttribute('data-number')) {
          var n = plainAmount(f.querySelector('input').value);
          if (n && !/^\d+(\.\d+)?$/.test(n)) mark(f);
          return;
        }
        if (!f.hasAttribute('data-required')) return;
        var radios = f.querySelectorAll('input[type="radio"]');
        if (radios.length) {
          var picked = f.querySelector('input[type="radio"]:checked');
          var other = f.querySelector('[data-other-text]');
          // "other" needs its own words, otherwise the answer says nothing
          if (!picked || (other && other.closest('.qf-choice').contains(picked) && !other.value.trim())) mark(f);
          return;
        }
        var input = f.querySelector('input, textarea');
        var v = input ? (input.value || '').trim() : '';
        if (!v || (input.hasAttribute('data-contact') && !isValidContact(v))) mark(f);
      });
      if (!ok) {
        e.preventDefault();
        if (statusEl) {
          statusEl.className = 'qf-form-status err';
          statusEl.textContent = T.surveyError;
        }
        var first = form.querySelector('.qf-field.is-invalid');
        if (first) first.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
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

  /** Survey fig.1: 2,207 dots light up one by one, the counter follows. */
  function initSurveyDots() {
    var canvas = document.querySelector('[data-sv-dots]');
    if (!canvas) return;
    var ctx = canvas.getContext('2d');
    var counter = document.querySelector('[data-sv-count]');
    var total = 2207, cols = 78;
    if (canvas.clientWidth && canvas.clientWidth < 600) {
      // narrow screens: a taller grid so the dots stay visible instead of a thin strip
      canvas.width = 720; canvas.height = 860; cols = 42;
    }
    var rows = Math.ceil(total / cols);
    var w = canvas.width, h = canvas.height, pad = 26;
    var gx = (w - pad * 2) / cols, gy = (h - pad * 2) / rows;
    var order = [];
    for (var i = 0; i < total; i++) order.push(i);
    for (var j = total - 1; j > 0; j--) {
      var k = Math.floor(Math.random() * (j + 1)), t = order[j];
      order[j] = order[k]; order[k] = t;
    }

    function drawDot(__i, __color, __r) {
      ctx.fillStyle = __color;
      ctx.beginPath();
      ctx.arc(pad + (__i % cols + 0.5) * gx, pad + (Math.floor(__i / cols) + 0.5) * gy, __r, 0, Math.PI * 2);
      ctx.fill();
    }
    function drawAll(__color) {
      ctx.fillStyle = '#0f0f12';
      ctx.fillRect(0, 0, w, h);
      for (var i = 0; i < total; i++) drawDot(i, __color, 2.4);
    }

    drawAll('#6f8fd8');
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;

    function run() {
      var lit = 0, start = null, dur = 5600;
      drawAll('#1c1c22');
      function frame(__ts) {
        if (start === null) start = __ts;
        var p = Math.min(1, (__ts - start) / dur);
        var target = Math.floor((1 - Math.pow(1 - p, 2.2)) * total);
        for (; lit < target; lit++) drawDot(order[lit], '#e8e8ec', 2.8);
        for (var b = Math.max(0, lit - 60); b < lit - 10; b++) drawDot(order[b], '#6f8fd8', 2.4);
        if (counter) counter.textContent = target.toLocaleString('en-US');
        if (p < 1) { requestAnimationFrame(frame); return; }
        drawAll('#6f8fd8');
        if (counter) counter.textContent = '2,207';
        setTimeout(run, 5000);
      }
      requestAnimationFrame(frame);
    }
    whenSeen(canvas, 0.35, run);
  }

  /** Survey figures, picker cards, section index and answer-length hints. */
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

    var form = document.querySelector('[data-survey-form]');
    if (!form) return;
    var art = {
      verify:    { img: 'bp_desk.jpg',      title: T.partVerify },
      explain:   { img: 'bp_chain.jpg',     title: T.partExplain },
      inventory: { img: 'bp_mainframe.jpg', title: T.partInventory },
      other:     { img: 'bp_desk.jpg',      title: T.partOther },
      none:      { img: 'bp_desk.jpg',      title: T.partNone }
    };
    var partImg = form.querySelector('[data-sv-part-img]');
    var partTitle = form.querySelector('[data-sv-part-title]');
    var picks = document.querySelectorAll('[data-sv-pick]');
    // the page's own picture and title, shown again when nothing is picked (e.g. after a reset)
    var partImgName = partImg && partImg.src.match(/[^\/]+\.jpg$/);
    var partDefault = partImgName ? { img: partImgName[0], title: partTitle.textContent } : null;

    function syncPicked() {
      var el = form.querySelector('input[name="situation"]:checked');
      var v = el ? el.value : '';
      picks.forEach(function (p) {
        var on = p.getAttribute('data-sv-pick') === v;
        if (p.hasAttribute('aria-pressed')) p.setAttribute('aria-pressed', on ? 'true' : 'false');
        var st = p.querySelector('.st');
        if (st) st.textContent = on ? T.picked : T.pick;
      });
      var shown = art[v] || partDefault;
      if (shown && partImg) {
        partImg.src = partImg.src.replace(/[^\/]+\.jpg$/, shown.img);
        partTitle.textContent = shown.title;
      }
      // parts 03–04 only exist on the story branch, which stays hidden until a situation other than "none" is picked
      document.querySelectorAll('[data-branch-link]').forEach(function (a) { a.hidden = !v || v === 'none'; });
    }

    picks.forEach(function (p) {
      p.addEventListener('click', function () {
        var radio = form.querySelector('input[name="situation"][value="' + p.getAttribute('data-sv-pick') + '"]');
        if (!radio) return;
        radio.checked = true;
        radio.dispatchEvent(new Event('change', { bubbles: true }));
        document.getElementById('sv-form').scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    });
    form.addEventListener('change', syncPicked);
    syncPicked();

    // /survey?pick=verify|explain|inventory (from the products page cards): same as clicking that card; other values are ignored
    var preset = new URLSearchParams(location.search).get('pick');
    if (['verify', 'explain', 'inventory'].indexOf(preset) >= 0) {
      var presetBtn = document.querySelector('[data-sv-pick="' + preset + '"]');
      if (presetBtn) presetBtn.click();
    }

    // section index: highlight the part on screen, tick parts whose required fields are answered
    var links = Array.prototype.slice.call(document.querySelectorAll('[data-sv-toc] a'));
    var parts = links.map(function (a) { return document.querySelector(a.getAttribute('href')); });
    var required = Array.prototype.slice.call(form.querySelectorAll('.qf-field[data-required]'));

    function partOf(__field) {
      var idx = -1;
      parts.forEach(function (p, i) {
        if (p && (p.compareDocumentPosition(__field) & Node.DOCUMENT_POSITION_FOLLOWING)) idx = i;
      });
      return idx;
    }
    function answered(__field) {
      if (__field.hasAttribute('data-amounts')) return !amountError(__field);
      if (__field.querySelector('input[type="radio"]')) {
        var picked = __field.querySelector('input[type="radio"]:checked');
        var other = __field.querySelector('[data-other-text]');
        return !!picked && !(other && picked.value === 'other' && !other.value.trim());
      }
      var input = __field.querySelector('input, textarea');
      var v = input ? input.value.trim() : '';
      if (v && input.hasAttribute('data-contact')) return isValidContact(v);
      return !!v;
    }
    // any answer at all, for parts with no required field (03): ticking says "I've been through this part"
    function touched(__field) {
      return Array.prototype.some.call(__field.querySelectorAll('input, textarea'), function (el) {
        return el.type === 'radio' ? el.checked : !!el.value.trim();
      });
    }
    var fields = Array.prototype.slice.call(form.querySelectorAll('.qf-field'));
    function syncDone() {
      links.forEach(function (a, i) {
        var inPart = function (f) { return partOf(f) === i && !f.closest('[hidden]'); };
        var fs = required.filter(inPart);
        a.classList.toggle('is-done', fs.length > 0 ? fs.every(answered) : fields.filter(inPart).some(touched));
      });
    }
    form.addEventListener('input', syncDone);
    form.addEventListener('change', syncDone);
    syncDone();

    if ('IntersectionObserver' in window) {
      var io = new IntersectionObserver(function (__entries) {
        __entries.forEach(function (e) {
          if (!e.isIntersecting) return;
          var i = parts.indexOf(e.target);
          links.forEach(function (a, k) { a.classList.toggle('is-now', k === i); });
        });
      }, { rootMargin: '-20% 0px -70% 0px' });
      parts.forEach(function (p) { if (p) io.observe(p); });
    }

    // answer-length hint under the long questions
    form.querySelectorAll('[data-sv-count-text]').forEach(function (t) {
      var out = t.parentNode.querySelector('.sv-cnt');
      if (!out) return;
      function sync() {
        var n = t.value.replace(/\s/g, '').length;
        out.textContent = n + T.countUnit + (n < 20 ? T.countHint : '');
      }
      t.addEventListener('input', sync);
      sync();
    });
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

  /** Products opening: the lens drifts over the report in a slow figure-eight; reduced motion parks it. */
  function initProductsLens() {
    var lens = document.querySelector('[data-pd-lens]');
    if (!lens) return;
    // lens centre, in percent of the picture
    function pos(__t) { return { x: 47 + 9 * Math.sin(__t), y: 55 + 7 * Math.sin(2 * __t) }; }
    function place(__p) {
      lens.style.setProperty('--x', __p.x + '%');
      lens.style.setProperty('--y', __p.y + '%');
    }
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) { place(pos(0.6)); return; }
    var t0 = performance.now();
    (function frame(__now) {
      place(pos((__now - t0) / 2600));
      requestAnimationFrame(frame);
    })(t0);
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
   * narrower so they never run under it). Narrower: the list is a closed "本文章節" box at the start of the article.
   */
  function initReader() {
    if (!document.documentElement.hasAttribute('data-reader')) return;
    var prose = document.querySelector('.qf-page > article.bl-post .bl-prose');
    if (!prose) return;
    var hs = Array.prototype.slice.call(prose.querySelectorAll(':scope > h2'));
    if (!hs.length) return;
    var en = (document.documentElement.lang || '').slice(0, 2) === 'en';
    var label = en ? 'Contents' : '本文章節';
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
    initSurveyForm();
    initContentSurvey();
    initSurveyDots();
    initSurveyVisuals();
    initProductsLens();
    initEvidenceMarks();
    initLangSwitcher();
    initViewSwitch();
    initLandingDemos();
  });
})();

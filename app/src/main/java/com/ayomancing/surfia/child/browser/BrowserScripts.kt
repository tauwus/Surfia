package com.ayomancing.surfia.child.browser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder

/**
 * JavaScript run in every page of Surfia's browser. The bootstrap script is added at document
 * start (or injected on page start/finish where WebView can't do that) and:
 * - blurs every image and video until Surfia says otherwise (`data-surfia-ok`),
 * - pauses media until the page text is judged safe,
 * - tags loaded images with `data-surfia-id` and reports them (id, src, natural size) to
 *   [BRIDGE_NAME].images, also images that load or change later; large images only once they
 *   come near the screen, images that failed to load with size 0,
 * - drops an image's id when its picture changes (a late verdict can't hit the new picture),
 *   and keeps a covered image covered, or rechecks it when the page puts another picture there,
 * - in the top frame, sends the title and the first 15k characters of body text to
 *   [BRIDGE_NAME].pageContent soon after the DOM is ready, and again when it grew (4 s later,
 *   and on load),
 * - applies Surfia's commands (reveal, cover, safe, block) and passes them on to iframes.
 */
internal object BrowserScripts {
    const val BRIDGE_NAME = "SurfiaBridge"
    private const val MAX_TEXT = 15_000

    /**
     * [label] is the text of the "Gambar diblokir" tile; [tileColor] and [textColor] are CSS
     * hex colors (the theme's blocked.main and onError, as in BlockedImageCover).
     */
    fun bootstrap(label: String, tileColor: String, textColor: String): String = BOOTSTRAP
        .replace("__BRIDGE__", BRIDGE_NAME)
        .replace("__MAX_TEXT__", MAX_TEXT.toString())
        .replace("__MIN_SIDE__", MIN_CHECKED_IMAGE_SIDE.toString())
        .replace("__MIN_LONG_SIDE__", MIN_CHECKED_IMAGE_LONG_SIDE.toString())
        .replace("__TILE_COLOR__", JsonPrimitive(tileColor).toString())
        .replace("__TILE_URI__", JsonPrimitive(tileUri(label, textColor)).toString())

    /** Sends the page text (once per document unless [force], e.g. after an in-page URL change). */
    fun extract(force: Boolean): String = "window.__surfia&&window.__surfia.extract($force)"

    fun reveal(ids: List<String>): String = command("reveal", ids)
    fun cover(ids: List<String>): String = command("cover", ids)
    val markSafe: String = command("safe", emptyList())
    val blockPage: String = command("block", emptyList())

    private fun command(type: String, ids: List<String>): String {
        val idsJson = JsonArray(ids.map { JsonPrimitive(it) }).toString()
        return "window.__surfia&&window.__surfia.apply({t:'$type',ids:$idsJson})"
    }

    /** An SVG data URI that mimics BlockedImageCover: the eye-off icon over [label]. */
    private fun tileUri(label: String, textColor: String): String {
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 120">""" +
            """<g transform="translate(84.5 22)" fill="${xml(textColor)}"><path d="$EYE_OFF_PATH"/></g>""" +
            """<text x="100" y="84" text-anchor="middle" font-family="sans-serif" font-weight="700" """ +
            """font-size="17" fill="${xml(textColor)}">${xml(label)}</text></svg>"""
        return "data:image/svg+xml;charset=utf-8," + URLEncoder.encode(svg, "UTF-8").replace("+", "%20")
    }

    private fun xml(text: String) = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    // browser_blocked_ic_image_blocked (31×31), the icon BlockedImageCover uses.
    private const val EYE_OFF_PATH =
        "M2.20544 0.379361C1.6995 -0.126454 0.88137 -0.126454 0.380806 0.379361" +
            "C-0.119759 0.885176 -0.125141 1.70309 0.375423 2.2089L28.7946 30.6206" +
            "C29.3005 31.1265 30.1186 31.1265 30.6192 30.6206" +
            "C31.1198 30.1148 31.1251 29.2969 30.6192 28.7965L25.4305 23.6092" +
            "C25.5759 23.48 25.7212 23.3509 25.8611 23.2218C28.3801 20.881 30.0648 18.0883 30.8668 16.1672" +
            "C31.0444 15.7421 31.0444 15.2686 30.8668 14.8435" +
            "C30.0648 12.9225 28.3801 10.1244 25.8611 7.78901C23.326 5.43751 19.8436 3.45192 15.4946 3.45192" +
            "C12.4374 3.45192 9.81079 4.43126 7.6363 5.83032L2.20544 0.379361ZM11.0057 9.18269" +
            "C12.2706 8.27868 13.8261 7.74596 15.5 7.74596C19.779 7.74596 23.2507 11.2167 23.2507 15.4946" +
            "C23.2507 17.1681 22.7178 18.7178 21.8136 19.9878L19.9459 18.1206" +
            "C20.6294 16.969 20.8609 15.5538 20.4895 14.1547C19.7521 11.3997 16.9156 9.76384 14.1598 10.501" +
            "C13.6969 10.6248 13.2609 10.8078 12.868 11.0391L11.0003 9.17193L11.0057 9.18269Z" +
            "M17.5076 22.9796C16.8671 23.1518 16.1943 23.2433 15.5 23.2433" +
            "C11.221 23.2433 7.74933 19.7725 7.74933 15.4946C7.74933 14.8005 7.84083 14.1278 8.01307 13.4875" +
            "L3.73405 9.2096C1.97938 11.1898 0.773722 13.2884 0.133215 14.8328" +
            "C-0.0444049 15.2579 -0.0444049 15.7314 0.133215 16.1565" +
            "C0.935194 18.0775 2.61989 20.8756 5.13886 23.211" +
            "C7.67397 25.5625 11.1564 27.5481 15.5054 27.5481C17.513 27.5481 19.3377 27.123 20.9685 26.4396" +
            "L17.513 22.985L17.5076 22.9796Z"

    private val BOOTSTRAP = """
(function () {
  if (window.__surfia) return;
  var isTop = window.top === window;
  var prefix = Math.random().toString(36).slice(2, 8);
  var counter = 0, safe = false, textSent = false, pending = [], timer = null;
  var TILE_COLOR = __TILE_COLOR__, TILE_URI = __TILE_URI__;
  var HIDE = 'img:not([data-surfia-ok]){filter:blur(24px)!important}';
  var HIDE_MEDIA = 'video:not([data-surfia-ok]){filter:blur(24px)!important}';

  function bridge() { return window.__BRIDGE__; }

  var style = null;
  function applyStyle() {
    var root = document.head || document.documentElement;
    if (!root) return false;
    if (!style) { style = document.createElement('style'); style.id = 'surfia-style'; }
    style.textContent = safe ? HIDE : HIDE + HIDE_MEDIA;
    if (!style.isConnected) root.appendChild(style);
    return true;
  }
  if (!applyStyle()) {
    new MutationObserver(function (m, o) { if (applyStyle()) o.disconnect(); })
      .observe(document, { childList: true, subtree: true });
  }

  function byId(id) {
    return document.querySelector('[data-surfia-id="' + String(id).replace(/"/g, '') + '"]');
  }
  function srcOf(el) { return el.currentSrc || el.src || ''; }

  // Large images are reported when they come near the screen (about one screen ahead), so
  // images keep being checked while the child scrolls instead of all at once on load.
  var io = ('IntersectionObserver' in window) ? new IntersectionObserver(function (entries) {
    for (var i = 0; i < entries.length; i++) {
      if (!entries[i].isIntersecting) continue;
      var el = entries[i].target, item = el.__surfiaItem;
      io.unobserve(el);
      el.__surfiaItem = null;
      if (item && el.getAttribute('data-surfia-id') === item.id) pending.push(withBytes(el, item));
    }
    if (pending.length && !timer) timer = setTimeout(flush, 100);
  }, { rootMargin: '100% 50% 100% 50%' }) : null;

  // Surfia can't download blob: images (maps, some apps' feeds): send a copy drawn on a canvas.
  function withBytes(el, item) {
    if (item.src.indexOf('blob:') !== 0) return item;
    try {
      var s = Math.min(1, 512 / Math.max(el.naturalWidth, el.naturalHeight));
      var c = document.createElement('canvas');
      c.width = Math.max(1, Math.round(el.naturalWidth * s));
      c.height = Math.max(1, Math.round(el.naturalHeight * s));
      c.getContext('2d').drawImage(el, 0, 0, c.width, c.height);
      item.src = c.toDataURL('image/jpeg', 0.85);
    } catch (e) {} // a cross-origin blob can't be read: it stays blurred
    return item;
  }
  function queue(item) {
    pending.push(item);
    if (!timer) timer = setTimeout(flush, 250);
  }
  function newId(el) {
    var id = prefix + '-' + (++counter);
    el.setAttribute('data-surfia-id', id);
    return id;
  }
  // The element shows a different picture now: blur it again and drop its id, so a verdict
  // still on its way for the old picture can't reveal or cover the new one.
  function forget(el) {
    el.removeAttribute('data-surfia-ok');
    el.removeAttribute('data-surfia-id');
    el.__surfiaSrc = null;
    if (el.__surfiaItem) { el.__surfiaItem = null; if (io) io.unobserve(el); }
  }

  function collect(el) {
    if (!el || el.tagName !== 'IMG') return;
    if (el.hasAttribute('data-surfia-cover')) { recheckCover(el); return; }
    var src = srcOf(el);
    if (!el.complete || !el.naturalWidth || !src || el.__surfiaSrc === src) return;
    forget(el);
    el.__surfiaSrc = src;
    var id = newId(el);
    var w = el.naturalWidth, h = el.naturalHeight;
    // Small images are shown without a check, so a short src is enough (it tells SVGs apart).
    if (Math.min(w, h) < __MIN_SIDE__ || Math.max(w, h) < __MIN_LONG_SIDE__) { queue({ id: id, src: src.slice(0, 64), w: w, h: h }); return; }
    if (src.length > 4200000) return; // too big to check: stays blurred
    var item = { id: id, src: src, w: w, h: h };
    if (io) { el.__surfiaItem = item; io.observe(el); } else queue(withBytes(el, item));
  }
  // An image that didn't load may be one Surfia refused (judged harmful before): report it
  // with size 0 so Surfia can put the tile there instead of an empty blurred box.
  function failed(el) {
    if (!el || el.tagName !== 'IMG' || el.hasAttribute('data-surfia-cover')) return;
    var src = srcOf(el);
    if (!/^https?:/i.test(src) || src.length > 2048 || el.__surfiaSrc === src) return;
    forget(el);
    el.__surfiaSrc = src;
    queue({ id: newId(el), src: src, w: 0, h: 0 });
  }
  function flush() {
    timer = null;
    if (!pending.length) return;
    var batch = pending; pending = [];
    try { bridge().images(JSON.stringify(batch)); } catch (e) {}
  }
  function scan() {
    var imgs = document.images;
    for (var i = 0; i < imgs.length; i++) collect(imgs[i]);
    flush();
  }

  // Images that load later (lazy loading, carousels) are reported when they load.
  document.addEventListener('load', function (e) { collect(e.target); }, true);
  document.addEventListener('error', function (e) { failed(e.target); }, true);
  // A new src hides the image again before it paints; it is reported when it loads. A covered
  // image whose element gets new sources is covered again (same picture) or rechecked.
  new MutationObserver(function (ms) {
    for (var i = 0; i < ms.length; i++) {
      var m = ms[i], el = m.target;
      if (m.type === 'childList') {
        if (el.tagName === 'PICTURE') {
          var img = el.querySelector('img[data-surfia-cover]');
          if (img) coverEl(img);
        }
        // Images loaded before they were added (maps, endless feeds) fire no load event here.
        for (var j = 0; j < m.addedNodes.length; j++) {
          var n = m.addedNodes[j];
          if (n.tagName === 'IMG') collect(n);
          else if (n.querySelectorAll) {
            var imgs = n.querySelectorAll('img');
            for (var k = 0; k < imgs.length; k++) collect(imgs[k]);
          }
        }
        continue;
      }
      if (el.tagName !== 'IMG') continue;
      if (el.hasAttribute('data-surfia-cover')) recheckCover(el);
      else if (el.__surfiaSrc !== undefined) forget(el);
    }
  }).observe(document, { attributes: true, attributeFilter: ['src', 'srcset'], childList: true, subtree: true });

  // No playing until the page is judged safe.
  document.addEventListener('play', function (e) {
    if (!safe && e.target && e.target.pause) e.target.pause();
  }, true);
  function pauseAll() {
    var media = document.querySelectorAll('video,audio');
    for (var i = 0; i < media.length; i++) { try { media[i].pause(); } catch (e) {} }
  }

  function reveal(ids) {
    for (var i = 0; i < ids.length; i++) {
      var el = byId(ids[i]);
      if (el && !el.hasAttribute('data-surfia-cover')) el.setAttribute('data-surfia-ok', '');
    }
  }
  function coverEl(el) {
    if (!el.hasAttribute('data-surfia-cover')) {
      // Remember what was there, to undo the cover if the page later puts another picture here.
      el.__surfiaStyle = el.getAttribute('style');
      el.__surfiaCoveredSrc = srcOf(el);
      // The tile takes the image's place at the same size (the tile's own shape is different).
      // Computed (layout) size, not getBoundingClientRect: that one is scaled by CSS transforms.
      var cs = window.getComputedStyle(el);
      var w = parseFloat(cs.width), h = parseFloat(cs.height);
      if (w > 0 && h > 0) {
        el.style.setProperty('width', w + 'px', 'important');
        el.style.setProperty('height', h + 'px', 'important');
      } else if (el.naturalWidth && el.naturalHeight) {
        el.style.setProperty('aspect-ratio', el.naturalWidth + ' / ' + el.naturalHeight, 'important');
      }
    }
    if (el.__surfiaItem) { el.__surfiaItem = null; if (io) io.unobserve(el); }
    var p = el.parentElement;
    if (p && p.tagName === 'PICTURE') {
      var sources = p.querySelectorAll('source');
      for (var i = 0; i < sources.length; i++) sources[i].remove();
    }
    el.setAttribute('data-surfia-cover', '');
    el.setAttribute('data-surfia-ok', '');
    el.removeAttribute('srcset');
    el.removeAttribute('sizes');
    el.src = TILE_URI;
    el.style.setProperty('object-fit', 'contain', 'important');
    el.style.setProperty('background', TILE_COLOR, 'important');
    el.style.setProperty('border-radius', '12px', 'important');
    el.style.setProperty('filter', 'none', 'important');
  }
  // The page changed a covered element: the same harmful picture (lazy loaders put it back) or
  // new sources keep the tile; a different picture undoes the cover and is checked like any other.
  function recheckCover(el) {
    var now = el.getAttribute('src');
    if (now === TILE_URI && !el.hasAttribute('srcset')) return;
    if (now === TILE_URI || !now || now === el.__surfiaCoveredSrc) { coverEl(el); return; }
    var st = el.__surfiaStyle;
    if (st == null) el.removeAttribute('style'); else el.setAttribute('style', st);
    el.removeAttribute('data-surfia-cover');
    el.__surfiaCoveredSrc = null;
    forget(el);
  }
  function cover(ids) {
    for (var i = 0; i < ids.length; i++) { var el = byId(ids[i]); if (el) coverEl(el); }
  }

  function apply(cmd) {
    if (!cmd) return;
    if (cmd.t === 'reveal') reveal(cmd.ids || []);
    else if (cmd.t === 'cover') cover(cmd.ids || []);
    else if (cmd.t === 'safe') { safe = true; applyStyle(); }
    else if (cmd.t === 'block') { safe = false; applyStyle(); pauseAll(); }
    for (var i = 0; i < window.frames.length; i++) {
      try { window.frames[i].postMessage({ __surfia: cmd }, '*'); } catch (e) {}
    }
  }
  // Iframes take commands from their parent frame only.
  window.addEventListener('message', function (e) {
    if (!isTop && e.source === window.parent && e.data && e.data.__surfia) apply(e.data.__surfia);
  });

  // The text is sent early (pages full of ads can take long to fire 'load') and again when it
  // grew, so Surfia judges the page as soon as it has text and again once it is complete.
  var lastLength = -1;
  function sendText(delay) {
    setTimeout(function () {
      var body = document.body;
      var text = body ? (body.innerText || '') : '';
      if (text.length > lastLength && text.length >= 80) {
        lastLength = text.length;
        try { bridge().pageContent(location.href, document.title || '', text.slice(0, __MAX_TEXT__)); } catch (e) {}
      }
      scan();
    }, delay);
  }
  function extract(force) {
    if (!isTop) { scan(); return; }
    if (force) lastLength = -1;
    sendText(force ? 1200 : 0);
  }
  document.addEventListener('DOMContentLoaded', function () {
    if (isTop) { sendText(700); sendText(4000); }
  });
  // Some sites block parsing with scripts for a long time: look for text every 1.5 s from the
  // start too (up to 18 s, or until there is plenty).
  if (isTop) {
    var polls = 0;
    var poll = setInterval(function () {
      if (++polls > 12 || lastLength > 3000) { clearInterval(poll); return; }
      sendText(0);
    }, 1500);
  }
  window.addEventListener('load', function () { extract(false); });

  Object.defineProperty(window, '__surfia', {
    value: Object.freeze({ apply: apply, extract: extract }),
    writable: false,
    configurable: false,
  });
})();
""".trimIndent()
}

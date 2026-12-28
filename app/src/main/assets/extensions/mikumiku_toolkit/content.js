/* MikuMiku Built-in GeckoView Content Script
 * Powers:
 * 1. Official Mozilla Readability (+ Zhihu Question/Answer & Zhuanlan visible-DOM reader)
 * 2. 6 manageable built-in extensions (reader_mode, page_cleaner, dark_mode, bilingual_translate, image_enhancer, web_font_tuner)
 * 3. Scroll direction/position reporting, scroll-to-top, selection & visible-text extraction for user-triggered AI
 * Strict security: NEVER reads cookies, passwords, or form inputs; NEVER bypasses paywalls/logins/captchas.
 */
(function () {
  if (window.__MIKU_GECKO_TOOLKIT_INIT__) return;
  window.__MIKU_GECKO_TOOLKIT_INIT__ = true;

  var NATIVE_APP = "mikumiku_toolkit";
  var port = null;
  var activeConfig = {
    readerModeEnabled: true,
    pageCleanerEnabled: true,
    darkModeEnabled: false,
    bilingualTranslateEnabled: true,
    imageEnhancerEnabled: true,
    webFontTunerEnabled: true,
    fontScalePercent: 100,
    fontFamily: "system",
    isZhihuHost: /(^|\.)zhihu\.com$/i.test(location.hostname || "")
  };

  function connectNativePort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener(handleNativeMessage);
      port.onDisconnect.addListener(function () {
        port = null;
      });
    } catch (e) {
      port = null;
    }
  }

  function postToNative(payload) {
    try {
      if (!port) connectNativePort();
      if (port) port.postMessage(payload);
    } catch (e) {}
  }

  function ensureStyleTag(id, cssText) {
    var existing = document.getElementById(id);
    if (!cssText) {
      if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
      return;
    }
    if (!existing) {
      existing = document.createElement("style");
      existing.id = id;
      (document.head || document.documentElement).appendChild(existing);
    }
    if (existing.textContent !== cssText) {
      existing.textContent = cssText;
    }
  }

  function applyExtensions() {
    // 1. Dark Mode Extension (non-destructive, protects images/videos/canvas from inversion)
    if (activeConfig.darkModeEnabled) {
      ensureStyleTag(
        "miku-ext-dark-css",
        "html { filter: invert(0.92) hue-rotate(180deg) !important; background: #121216 !important; }\n" +
        "img, video, picture, canvas, svg, iframe, [style*='background-image'] { filter: invert(1) hue-rotate(180deg) !important; }"
      );
    } else {
      ensureStyleTag("miku-ext-dark-css", "");
    }

    // 2. Web Font Tuner Extension
    if (activeConfig.webFontTunerEnabled && (activeConfig.fontScalePercent !== 100 || activeConfig.fontFamily !== "system")) {
      var scale = Math.max(80, Math.min(160, Number(activeConfig.fontScalePercent) || 100));
      var familyCss = activeConfig.fontFamily === "serif"
        ? "font-family: Georgia, 'Noto Serif SC', serif !important;"
        : (activeConfig.fontFamily === "sans" ? "font-family: -apple-system, 'Noto Sans SC', sans-serif !important;" : "");
      ensureStyleTag(
        "miku-ext-font-css",
        "body, p, article, section, li { " + (scale !== 100 ? ("font-size: " + scale + "% !important; ") : "") + familyCss + " }"
      );
    } else {
      ensureStyleTag("miku-ext-font-css", "");
    }

    // 3. Page Cleaner Extension (strictly cosmetic removal of intrusive app-download banners; NEVER blocks login/captcha/media!)
    if (activeConfig.pageCleanerEnabled) {
      var cleanerCss =
        ".OpenInAppButton, .MobileAppHeader-downloadLink, .DownloadGuide, .AppBanner, " +
        "[class*='OpenInApp'], [class*='open-in-app'], [class*='download-banner'] { display: none !important; }";
      if (activeConfig.isZhihuHost) {
        cleanerCss += "\n.ModalWrap-body .OpenInApp, .AppHeader-download, .DownloadAppButton, " +
          ".MobileModal-wrapper[data-za-detail-view-path-module='OpenInApp'] { display: none !important; }";
      }
      ensureStyleTag("miku-ext-cleaner-css", cleanerCss);
    } else {
      ensureStyleTag("miku-ext-cleaner-css", "");
    }
  }

  // 4. Image Enhancer Extension: tap on large article image notifies native lightbox
  document.addEventListener("dblclick", function (ev) {
    if (!activeConfig.imageEnhancerEnabled) return;
    var el = ev.target;
    if (el && el.tagName === "IMG") {
      var src = el.currentSrc || el.getAttribute("src") || el.getAttribute("data-original") || "";
      if (src && (el.naturalWidth >= 180 || el.width >= 160)) {
        ev.preventDefault();
        var gallery = [];
        var imgs = document.querySelectorAll("article img, main img, .RichContent img, .Post-RichText img, img");
        for (var i = 0; i < imgs.length && gallery.length < 40; i++) {
          var s = imgs[i].currentSrc || imgs[i].getAttribute("src") || imgs[i].getAttribute("data-original") || "";
          if (s && s.indexOf("http") === 0 && (imgs[i].naturalWidth >= 180 || imgs[i].width >= 160) && gallery.indexOf(s) === -1) {
            gallery.push(s);
          }
        }
        if (gallery.indexOf(src) === -1) gallery.unshift(src);
        postToNative({ type: "open_image_lightbox", currentUrl: src, images: gallery });
      }
    }
  }, true);

  // Extract structured blocks from cleaned HTML container (preserving headings, quotes, code, lists, tables, images)
  function extractStructuredBlocks(container) {
    var blocks = [];
    var images = [];
    if (!container) return { blocks: blocks, images: images };
    var nodes = container.querySelectorAll("h1,h2,h3,h4,p,blockquote,pre,ul,ol,table,img,figure");
    var seenText = {};
    for (var i = 0; i < nodes.length && blocks.length < 320; i++) {
      var n = nodes[i];
      var tag = n.tagName.toLowerCase();
      if (tag === "img") {
        var src = n.getAttribute("data-original") || n.getAttribute("data-actualsrc") || n.currentSrc || n.getAttribute("src") || "";
        if (src && src.indexOf("http") === 0 && images.indexOf(src) === -1) {
          images.push(src);
          blocks.push({ kind: "image", text: n.getAttribute("alt") || "", url: src });
        }
        continue;
      }
      if (tag === "figure") continue;
      if (n.closest && n.closest("blockquote,pre,table") && tag === "p") continue;
      var txt = (n.innerText || n.textContent || "").replace(/\s+\n/g, "\n").trim();
      if (!txt || txt.length < 2) continue;
      if (seenText[txt]) continue;
      seenText[txt] = true;

      if (tag === "h1" || tag === "h2" || tag === "h3" || tag === "h4") {
        blocks.push({ kind: "heading", text: txt, url: "" });
      } else if (tag === "blockquote") {
        blocks.push({ kind: "quote", text: txt, url: "" });
      } else if (tag === "pre") {
        blocks.push({ kind: "code", text: (n.textContent || "").trim(), url: "" });
      } else if (tag === "ul" || tag === "ol") {
        var items = [];
        var lis = n.querySelectorAll(":scope > li");
        for (var j = 0; j < lis.length; j++) {
          var lt = (lis[j].innerText || "").trim();
          if (lt) items.push("• " + lt);
        }
        if (items.length > 0) blocks.push({ kind: "list", text: items.join("\n"), url: "" });
      } else if (tag === "table") {
        var rows = [];
        var trs = n.querySelectorAll("tr");
        for (var r = 0; r < trs.length && r < 40; r++) {
          var cells = [];
          var tds = trs[r].querySelectorAll("th,td");
          for (var c = 0; c < tds.length; c++) cells.push((tds[c].innerText || "").trim());
          if (cells.length > 0) rows.push(cells.join(" | "));
        }
        if (rows.length > 0) blocks.push({ kind: "table", text: rows.join("\n"), url: "" });
      } else {
        blocks.push({ kind: "paragraph", text: txt, url: "" });
      }
    }
    return { blocks: blocks, images: images };
  }

  function extractZhihuSpecialized() {
    if (!activeConfig.isZhihuHost) return null;
    var titleEl = document.querySelector("h1.QuestionHeader-title, h1.Post-Title, .QuestionHeader-title, header h1, h1");
    var title = titleEl ? (titleEl.innerText || "").trim() : (document.title || "");
    var authorEl = document.querySelector(".AuthorInfo-name, .UserLink-link, [itemprop='author'] [itemprop='name']");
    var author = authorEl ? (authorEl.innerText || "").trim() : "";
    var timeEl = document.querySelector(".ContentItem-time, time, .Post-Time");
    var publishedTime = timeEl ? (timeEl.innerText || "").trim() : "";

    var bodyContainer =
      document.querySelector(".Post-RichTextContainer .RichText") ||
      document.querySelector(".AnswerItem .RichContent-inner .RichText") ||
      document.querySelector(".RichContent-inner .RichText") ||
      document.querySelector(".RichText.ztext");

    if (!bodyContainer) return null;
    var extracted = extractStructuredBlocks(bodyContainer);
    var totalLen = 0;
    for (var i = 0; i < extracted.blocks.length; i++) {
      if (extracted.blocks[i].kind !== "image") totalLen += extracted.blocks[i].text.length;
    }
    if (totalLen < 60) return null;
    return {
      ok: true,
      url: location.href,
      title: title || document.title || location.hostname,
      author: author,
      publishedTime: publishedTime,
      siteName: "知乎",
      leadImageUrl: extracted.images[0] || "",
      blocks: extracted.blocks,
      images: extracted.images
    };
  }

  function extractReadableArticle() {
    // 1. Specialized Zhihu visible-DOM extractor first on zhihu.com
    var zh = extractZhihuSpecialized();
    if (zh) return zh;

    // 2. Official Mozilla Readability on cloned document (never mutates live page!)
    try {
      if (typeof Readability === "function") {
        var docClone = document.cloneNode(true);
        var parsed = new Readability(docClone, { charThreshold: 120 }).parse();
        if (parsed && parsed.content) {
          var tmp = document.createElement("div");
          tmp.innerHTML = parsed.content;
          var extracted = extractStructuredBlocks(tmp);
          if (extracted.blocks.length === 0 && parsed.textContent) {
            var lines = parsed.textContent.split(/\n+/).map(function (s) { return s.trim(); }).filter(function (s) { return s.length > 10; });
            for (var i = 0; i < lines.length && i < 260; i++) {
              extracted.blocks.push({ kind: "paragraph", text: lines[i], url: "" });
            }
          }
          var ogImg = (document.querySelector("meta[property='og:image']") || {}).content || "";
          return {
            ok: extracted.blocks.length > 0,
            url: location.href,
            title: (parsed.title || document.title || location.hostname).trim(),
            author: (parsed.byline || "").trim(),
            publishedTime: (parsed.publishedTime || "").trim(),
            siteName: (parsed.siteName || location.hostname || "").trim(),
            leadImageUrl: ogImg || extracted.images[0] || "",
            blocks: extracted.blocks,
            images: extracted.images
          };
        }
      }
    } catch (e) {}

    // 3. Fallback semantic main/article extraction for dynamic novel/blog pages
    var mainEl = document.querySelector("article, main, #content, .article-content, .post-content, .content");
    if (mainEl) {
      var fb = extractStructuredBlocks(mainEl);
      if (fb.blocks.length >= 2) {
        return {
          ok: true,
          url: location.href,
          title: (document.title || location.hostname).trim(),
          author: "",
          publishedTime: "",
          siteName: location.hostname || "",
          leadImageUrl: fb.images[0] || "",
          blocks: fb.blocks,
          images: fb.images
        };
      }
    }
    return { ok: false, url: location.href, title: document.title || "", blocks: [], images: [] };
  }

  function detectReaderReadiness() {
    if (!activeConfig.readerModeEnabled) {
      postToNative({ type: "reader_availability", url: location.href, available: false });
      return;
    }
    try {
      var available = false;
      if (activeConfig.isZhihuHost && document.querySelector(".RichText.ztext, .Post-RichText")) {
        available = true;
      } else if (typeof isProbablyReaderable === "function") {
        available = Boolean(isProbablyReaderable(document, { minContentLength: 140, minScore: 18 }));
      } else {
        var textLen = (document.body && document.body.innerText ? document.body.innerText.trim().length : 0);
        available = textLen > 500;
      }
      postToNative({ type: "reader_availability", url: location.href, available: available });
    } catch (e) {}
  }

  // Bilingual in-page translation injection (reversible)
  function applyBilingualParagraphs(translations) {
    removeBilingualParagraphs();
    if (!Array.isArray(translations) || translations.length === 0) return 0;
    var paras = document.querySelectorAll("article p, main p, .RichText p, p");
    var injected = 0;
    for (var i = 0; i < paras.length && injected < translations.length; i++) {
      var p = paras[i];
      var orig = (p.innerText || "").trim();
      if (orig.length < 18) continue;
      var trText = translations[injected];
      if (!trText) continue;
      var div = document.createElement("div");
      div.className = "miku-bilingual-tr";
      div.style.cssText = "margin-top:4px;margin-bottom:10px;padding:6px 10px;border-left:3px solid #ec4899;background:rgba(236,72,153,0.08);font-size:0.92em;line-height:1.6;border-radius:4px;";
      div.textContent = trText;
      if (p.parentNode) {
        p.parentNode.insertBefore(div, p.nextSibling);
        injected++;
      }
    }
    return injected;
  }

  function removeBilingualParagraphs() {
    var nodes = document.querySelectorAll(".miku-bilingual-tr");
    for (var i = 0; i < nodes.length; i++) {
      if (nodes[i].parentNode) nodes[i].parentNode.removeChild(nodes[i]);
    }
  }

  function collectTranslatableParagraphs() {
    var paras = document.querySelectorAll("article p, main p, .RichText p, p");
    var out = [];
    for (var i = 0; i < paras.length && out.length < 25; i++) {
      var txt = (paras[i].innerText || "").trim();
      if (txt.length >= 18) out.push(txt.slice(0, 420));
    }
    return out;
  }

  function handleNativeMessage(msg) {
    if (!msg || typeof msg !== "object") return;
    switch (msg.type) {
      case "sync_config":
        activeConfig = Object.assign({}, activeConfig, msg.config || {});
        applyExtensions();
        detectReaderReadiness();
        break;
      case "extract_reader": {
        var article = extractReadableArticle();
        postToNative({ type: "reader_article", requestId: msg.requestId || "", article: article });
        break;
      }
      case "extract_page_text": {
        // Strictly visible text only — NEVER touches password/input fields or cookies!
        var selection = "";
        try { selection = String(window.getSelection ? window.getSelection().toString() : "").trim(); } catch (e) {}
        var bodyText = "";
        try {
          var target = document.querySelector("article, main, .RichText.ztext") || document.body;
          bodyText = target ? String(target.innerText || "").trim().slice(0, 12000) : "";
        } catch (e) {}
        postToNative({
          type: "page_text_result",
          requestId: msg.requestId || "",
          url: location.href,
          title: document.title || "",
          selection: selection.slice(0, 1500),
          text: bodyText,
          paragraphs: collectTranslatableParagraphs()
        });
        break;
      }
      case "apply_bilingual": {
        var count = applyBilingualParagraphs(msg.translations || []);
        postToNative({ type: "bilingual_applied", count: count });
        break;
      }
      case "clear_bilingual":
        removeBilingualParagraphs();
        break;
      case "scroll_to_top":
        try { window.scrollTo({ top: 0, behavior: "smooth" }); } catch (e) { window.scrollTo(0, 0); }
        break;
      case "find_in_page": {
        var q = String(msg.query || "");
        var backwards = Boolean(msg.backwards);
        var found = false;
        try { if (q) found = Boolean(window.find(q, false, backwards, true, false, false, false)); } catch (e) {}
        postToNative({ type: "find_result", query: q, found: found });
        break;
      }
    }
  }

  // Throttled scroll reporter for Via-style toolbar auto-hide & restore
  var lastScrollY = window.scrollY || 0;
  var scrollTimer = null;
  window.addEventListener("scroll", function () {
    if (scrollTimer) return;
    scrollTimer = setTimeout(function () {
      scrollTimer = null;
      var curY = Math.round(window.scrollY || 0);
      var delta = curY - lastScrollY;
      lastScrollY = curY;
      if (Math.abs(delta) >= 18 || curY <= 24) {
        postToNative({ type: "scroll_state", scrollY: curY, deltaY: delta });
      }
    }, 110);
  }, { passive: true });

  // Wait for dynamic SPA content (Zhihu/novel pages) to settle before probing Readability
  connectNativePort();
  applyExtensions();
  setTimeout(detectReaderReadiness, 600);
  setTimeout(detectReaderReadiness, 2200);
})();

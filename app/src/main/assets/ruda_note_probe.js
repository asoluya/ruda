/* 2.0.18：剪贴板笔记链接预览用。在隐藏 WebView 里读完页面后执行，
   取标题 / 首图 / 作者，返回 JSON 字符串。取不到的字段留空，由原生侧兜底。
   2.0.19：补了 __INITIAL_STATE__ 兜底、图片地址统一 https、放宽首图判断
   （隐藏 WebView 里图片不一定解码，naturalWidth 常常是 0）。 */
(function () {
  function trim(s) {
    return String(s == null ? "" : s).replace(/^\s+|\s+$/g, "");
  }

  function meta(names) {
    for (var i = 0; i < names.length; i++) {
      var el = document.querySelector(
        "meta[property='" + names[i] + "']") ||
        document.querySelector("meta[name='" + names[i] + "']");
      if (el && el.content) {
        return trim(el.content);
      }
    }
    return "";
  }

  function text(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && el.textContent && trim(el.textContent)) {
        return trim(el.textContent);
      }
    }
    return "";
  }

  function absolute(url) {
    if (!url) return "";
    var s = String(url);
    if (s.indexOf("//") === 0) return "https:" + s;
    if (s.indexOf("data:") === 0) return "";
    if (s.indexOf("http://") === 0) return "https://" + s.substring(7);
    return s;
  }

  /* 服务端塞在页面里的初始数据，比 DOM 稳，页面还没渲染完也能读到 */
  function fromState() {
    try {
      var st = window.__INITIAL_STATE__;
      if (!st) return null;
      var map = (st.note && st.note.noteDetailMap) ||
        (st.noteDetailMap ? st.noteDetailMap : null);
      if (!map) return null;
      for (var key in map) {
        if (!map.hasOwnProperty(key)) continue;
        var item = map[key];
        var n = item && (item.note || item);
        if (!n) continue;
        var img = "";
        if (n.imageList && n.imageList.length) {
          var f = n.imageList[0];
          img = f.urlDefault || f.urlPre || f.url ||
            (f.infoList && f.infoList[0] && f.infoList[0].url) || "";
        }
        if (!n.title && !img) continue;
        return {
          t: trim(n.title),
          i: absolute(img),
          a: trim(n.user && n.user.nickname)
        };
      }
    } catch (e) {
    }
    return null;
  }

  function pickImg(img) {
    var src = absolute(img.currentSrc || img.src || img.getAttribute("data-src") || "");
    if (!src) return "";
    var w = img.naturalWidth || img.width || 0;
    var h = img.naturalHeight || img.height || 0;
    /* 头像 / 表情很小，别当首图；拿不到尺寸就先放过 */
    if (w > 0 && w < 120) return "";
    if (h > 0 && h < 120 && w > 0 && w < 200) return "";
    return src;
  }

  /* 页面源码里直接找 CDN 图：有些图只挂在内联 JSON 里，DOM 里根本没有 */
  function fromHtml() {
    try {
      var html = (document.documentElement.innerHTML || "").replace(/\\\//g, "/");
      var re = /https?:\/\/[^"'\s<>]{4,300}(xhscdn\.com|xhscdn\.net|ci\.xiaohongshu\.com)[^"'\s<>]{0,300}/gi;
      var m;
      while ((m = re.exec(html)) !== null) {
        var url = m[0];
        var lower = url.toLowerCase();
        if (lower.indexOf("avatar") >= 0 || lower.indexOf("emoji") >= 0 ||
          lower.indexOf("icon") >= 0 || lower.indexOf("logo") >= 0) continue;
        return absolute(url);
      }
    } catch (e) {
    }
    return "";
  }

  function firstImage() {
    var src = absolute(meta(["og:image", "og:image:url", "twitter:image"]));
    if (src) return src;

    var selectors = [
      ".media-container img",
      ".note-slider img",
      ".swiper-slide img",
      ".note-detail img",
      "#noteContainer img",
      ".note-content img",
      ".note-scroller img",
      ".carousel img",
      "img[src*='xhscdn']",
      "img[data-src*='xhscdn']"
    ];
    for (var i = 0; i < selectors.length; i++) {
      var list = document.querySelectorAll(selectors[i]);
      for (var j = 0; j < list.length; j++) {
        var picked = pickImg(list[j]);
        if (picked) return picked;
      }
    }

    /* 兜底：页面里面积最大的一张图 */
    var best = "";
    var bestArea = 0;
    var imgs = document.getElementsByTagName("img");
    for (var k = 0; k < imgs.length; k++) {
      var img = imgs[k];
      var w = img.naturalWidth || img.width || 0;
      var h = img.naturalHeight || img.height || 0;
      var area = w * h;
      var candidate = absolute(img.currentSrc || img.src ||
        img.getAttribute("data-src") || "");
      if (candidate && area > bestArea) {
        bestArea = area;
        best = candidate;
      }
    }
    if (bestArea > 20000) return best;
    return fromHtml();
  }

  function title() {
    var t = meta(["og:title", "twitter:title"]);
    if (t) {
      return trim(t.replace(/\s*-\s*小红书.*$/, ""));
    }
    t = text(["#detail-title", ".note-content .title", ".note-detail .title",
      ".note-scroller .title", ".title", "h1"]);
    if (t) return t;
    t = trim((document.title || "").replace(/\s*-\s*小红书.*$/, ""));
    if (t && t.indexOf("小红书") !== 0) return t;
    return "";
  }

  function author() {
    return text([".author-wrapper .username", ".author-container .name",
      ".author-wrapper .name", ".username", ".name-detail"]);
  }

  var state = fromState() || {};
  var out = {
    t: state.t || title(),
    i: state.i || firstImage(),
    a: state.a || author(),
    u: location.href,
    n: location.href.indexOf("/explore/") >= 0 ||
      location.href.indexOf("/discovery/item") >= 0 ||
      location.href.indexOf("/red_video") >= 0
  };
  return JSON.stringify(out);
})()

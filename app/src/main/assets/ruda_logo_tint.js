/* ruda 顶部 logo 主题色化（1.6.18）
 *
 * 站点 logo 是位图，CSS 只能整体铺色（alpha 遮罩会糊成一整块，白字也会丢），所以：
 *   1) 基线方案：给 img 加 filter 把品牌红做色相/饱和度映射——不读像素，任何来源都能用；
 *   2) 精确方案：把位图画进 canvas，只把「彩色像素（品牌红）」替换成主题色，白字与透明区保留，
 *      成功就换成这张精确配色的图；跨域被污染（getImageData 抛错）时安静地留在方案 1。
 * 尺寸按位图原始比例算，高度对齐站点 header-logo 的 32px。
 */
(function () {
  if (window.__rudaLogoTint) {
    try { window.__rudaLogoTint.run(); } catch (e) { }
    return;
  }

  /* 站点品牌红 #FF2442 的 HSL */
  var LOGO_HUE = 352;
  var LOGO_SAT = 1.0;
  var LOGO_LUM = 0.571;
  var LOGO_HEIGHT = 32;

  function hexToRgb(hex) {
    var m = /^#?([0-9a-f]{6})$/i.exec(String(hex || '').trim());
    if (!m) { return [232, 67, 74]; }
    var n = parseInt(m[1], 16);
    return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
  }

  function rgbToHsl(r, g, b) {
    r /= 255; g /= 255; b /= 255;
    var max = Math.max(r, g, b), min = Math.min(r, g, b);
    var h = 0, s = 0, l = (max + min) / 2;
    if (max !== min) {
      var d = max - min;
      s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
      if (max === r) { h = (g - b) / d + (g < b ? 6 : 0); }
      else if (max === g) { h = (b - r) / d + 2; }
      else { h = (r - g) / d + 4; }
      h *= 60;
    }
    return [h, s, l];
  }

  function normHue(deg) {
    var d = deg % 360;
    if (d > 180) { d -= 360; }
    if (d < -180) { d += 360; }
    return d;
  }

  function clamp(v, lo, hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }

  function filterFor(hex) {
    var rgb = hexToRgb(hex);
    var hsl = rgbToHsl(rgb[0], rgb[1], rgb[2]);
    var hue = normHue(hsl[0] - LOGO_HUE);
    var sat = clamp(hsl[1] / LOGO_SAT, 0.25, 2.2);
    var lum = clamp(hsl[2] / LOGO_LUM, 0.65, 1.45);
    return 'hue-rotate(' + hue.toFixed(1) + 'deg) saturate(' + sat.toFixed(2)
      + ') brightness(' + lum.toFixed(2) + ')';
  }

  /* 2.0.2：值没变就不写 CSS 变量（原来每次 run 都写，触发样式重算） */
  function applySize(root, lg) {
    var nw = lg.naturalWidth || 0;
    var nh = lg.naturalHeight || 0;
    if (nw <= 0 || nh <= 0) { return; }
    var h = LOGO_HEIGHT + 'px';
    var w = Math.round(nw * LOGO_HEIGHT / nh) + 'px';
    if (root.style.getPropertyValue('--ruda-logo-h') !== h) {
      root.style.setProperty('--ruda-logo-h', h);
    }
    if (root.style.getPropertyValue('--ruda-logo-w') !== w) {
      root.style.setProperty('--ruda-logo-w', w);
    }
  }

  /* 把品牌红像素换成主题色，白字/透明区原样保留 */
  function repaint(root, src, hex) {
    var rgb = hexToRgb(hex);
    var im = new Image();
    im.crossOrigin = 'anonymous';
    im.onload = function () {
      try {
        var w = im.naturalWidth, h = im.naturalHeight;
        if (!w || !h) { return; }
        var canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        var ctx = canvas.getContext('2d');
        ctx.drawImage(im, 0, 0);
        var data = ctx.getImageData(0, 0, w, h);
        var p = data.data;
        for (var i = 0; i < p.length; i += 4) {
          if (p[i + 3] < 6) { continue; }
          var r = p[i], g = p[i + 1], b = p[i + 2];
          if (Math.max(r, g, b) - Math.min(r, g, b) >= 40) {
            p[i] = rgb[0];
            p[i + 1] = rgb[1];
            p[i + 2] = rgb[2];
          }
        }
        ctx.putImageData(data, 0, 0);
        root.style.setProperty('--ruda-logo-img', 'url("' + canvas.toDataURL('image/png') + '")');
        root.classList.add('ruda-logo-color');
      } catch (e) {
        /* 跨域污染：保留 filter 方案 */
        root.classList.remove('ruda-logo-color');
      }
    };
    im.src = src;
  }

  var paintedKey = '';

  function run() {
    var root = document.documentElement;
    if (!root) { return; }
    var mode = window.__rudaLogoMode | 0;
    root.classList.toggle('ruda-logo-tint', mode === 1);
    root.classList.toggle('ruda-logo-official', mode === 2);
    if (mode !== 1) {
      root.classList.remove('ruda-logo-color');
      paintedKey = '';
      return;
    }

    var hex = window.__rudaPrimaryHex || '#e8434a';
    root.style.setProperty('--ruda-logo-filter', filterFor(hex));

    var lg = document.querySelector('img.header-logo')
      || document.querySelector('a#link-guide img');
    if (!lg) { return; }
    applySize(root, lg);

    var src = lg.currentSrc || lg.src || lg.getAttribute('src') || '';
    if (!src) { return; }
    var key = src + '|' + hex;
    if (key === paintedKey) { return; }
    paintedKey = key;
    repaint(root, src, hex);
  }

  window.__rudaLogoTint = { run: run };

  run();
  window.setTimeout(run, 400);
  window.setTimeout(run, 1200);
  /* 2.0.2：只观察顶部 header 容器（原来观察整个 document 子树，
     首页每 150ms 一次 run，滚动/视频页尤其费电）；容器还没出来时定时补挂。 */
  if (window.MutationObserver) {
    var timer = 0;
    var observedTarget = null;
    var observer = new MutationObserver(function () {
      if (timer) { return; }
      timer = window.setTimeout(function () { timer = 0; run(); }, 150);
    });
    var attach = function () {
      var target = document.querySelector('#global>.header-container')
        || document.querySelector('#global header')
        || document.querySelector('header');
      if (!target) { return false; }
      if (target === observedTarget) { return true; }
      try {
        observer.observe(target, {
          childList: true,
          subtree: true,
          attributes: true,
          attributeFilter: ['src', 'class']
        });
        observedTarget = target;
        return true;
      } catch (e) { return false; }
    };
    if (!attach()) {
      window.setTimeout(attach, 600);
      window.setTimeout(attach, 2000);
    }
    window.setTimeout(attach, 400);
    window.setTimeout(attach, 1200);
  }
})();

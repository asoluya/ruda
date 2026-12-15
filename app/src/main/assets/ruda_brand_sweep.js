/* ruda 主题色增量扫描（2.0.2）
 * 站点部分强调色是硬编码（红色短条、按钮描边等），无法只靠 CSS 变量覆盖。
 * 这里在频道容器里找出"红色"的伪元素短条或独立小元素，打上 data-ruda-bar，
 * 由 ruda_glass.css 里的 [data-ruda-bar] 规则统一改写成 var(--ruda-primary)。
 *
 * 2.0.2：原来每次 DOM 变化都 querySelectorAll('*') 全量重扫，每个元素 2~3 次
 * getComputedStyle（频道容器上千节点）；现在只扫 MutationObserver 报上来的新增节点
 * 与 class 变化的元素，120ms 合并一次。
 */
(function () {
  if (window.__rudaBarSweep) {
    try { window.__rudaBarSweep.run(); } catch (e) { }
    return;
  }

  var ROOTS = '.channel-container,#channel-container,.channel-scroll-container';
  var RED_MIN_R = 190;
  var RED_MAX_G = 130;
  var RED_MAX_B = 130;

  function isRed(value) {
    var m = /rgba?\((\d+)[,\s]+(\d+)[,\s]+(\d+)/i.exec(String(value || ''));
    if (!m) { return false; }
    var r = parseInt(m[1], 10);
    var g = parseInt(m[2], 10);
    var b = parseInt(m[3], 10);
    return r >= RED_MIN_R && g <= RED_MAX_G && b <= RED_MAX_B;
  }

  /* 只调整伪元素（短条）颜色；带文字的元素永远不铺底色，
   * 否则选中的频道会变成一整块矩形色块（1.6.15 的缺陷）。 */
  function markIfBar(el) {
    if (!el || el.nodeType !== 1) { return false; }
    if (el.getAttribute('data-ruda-bar') === 'pseudo'
      || el.getAttribute('data-ruda-bar') === 'self') { return false; }
    var pseudo = ['::after', '::before'];
    for (var k = 0; k < pseudo.length; k++) {
      var cs = null;
      try { cs = window.getComputedStyle(el, pseudo[k]); } catch (e) { }
      if (!cs) { continue; }
      if (!cs.content || cs.content === 'none' || cs.content === 'normal') { continue; }
      if (isRed(cs.backgroundColor)) {
        el.setAttribute('data-ruda-bar', 'pseudo');
        return true;
      }
    }
    try {
      var own = window.getComputedStyle(el);
      var text = (el.textContent || '').trim();
      /* 纯色小条：无子节点、无文字、窄矮；有任何文字一律不动 */
      if (!text && el.children.length === 0
        && parseFloat(own.height) <= 6 && parseFloat(own.width) <= 80
        && isRed(own.backgroundColor)) {
        el.setAttribute('data-ruda-bar', 'self');
        return true;
      }
    } catch (e2) { }
    return false;
  }

  /* 只扫一个节点及其子树（增量用） */
  function scanSubtree(el) {
    if (!el || el.nodeType !== 1) { return; }
    markIfBar(el);
    var nodes;
    try { nodes = el.querySelectorAll('*'); } catch (e) { return; }
    for (var i = 0; i < nodes.length; i++) {
      markIfBar(nodes[i]);
    }
  }

  /* 全量扫描：只在首次 run() 与两次定时兜底时执行 */
  function sweep() {
    var roots = document.querySelectorAll(ROOTS);
    for (var i = 0; i < roots.length; i++) {
      scanSubtree(roots[i]);
    }
  }

  var pendingNodes = [];
  var pendingTimer = 0;

  function scheduleNode(node) {
    if (!node || node.nodeType !== 1) { return; }
    if (pendingNodes.length < 500) { pendingNodes.push(node); }
    if (pendingTimer) { return; }
    pendingTimer = window.setTimeout(function () {
      pendingTimer = 0;
      var list = pendingNodes;
      pendingNodes = [];
      for (var i = 0; i < list.length; i++) {
        try { scanSubtree(list[i]); } catch (e) { }
      }
    }, 120);
  }

  function observe() {
    if (!window.MutationObserver) { return; }
    var roots = document.querySelectorAll(ROOTS);
    for (var i = 0; i < roots.length; i++) {
      if (roots[i].getAttribute('data-ruda-bar-observed') === '1') { continue; }
      roots[i].setAttribute('data-ruda-bar-observed', '1');
      var observer = new MutationObserver(function (records) {
        /* 2.0.17：原生主题下不再标记任何元素（已建的观察器也会走到这里） */
        if (window.__rudaNativeTheme) { return; }
        for (var r = 0; r < records.length; r++) {
          var record = records[r];
          if (record.type === 'attributes') {
            scheduleNode(record.target);
            continue;
          }
          var added = record.addedNodes;
          for (var a = 0; a < added.length; a++) {
            scheduleNode(added[a]);
          }
        }
      });
      observer.observe(roots[i], { attributes: true, attributeFilter: ['class'], childList: true, subtree: true });
    }
  }

  function run() {
    /* 2.0.17：原生主题下不启动扫描 */
    if (window.__rudaNativeTheme) { return; }
    sweep();
    observe();
  }

  window.__rudaBarSweep = { run: run, sweep: sweep, scan: scanSubtree };

  run();
  window.setTimeout(run, 400);
  window.setTimeout(run, 1500);
})();

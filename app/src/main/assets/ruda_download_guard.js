/*
 * ruda download guard v2 (1.6.10)
 *
 * 悬浮球下载只从「笔记主媒体」里取内容：
 *   1. 笔记主区域的 <video>（含 shadow DOM / 同源 iframe 内的 video），排除评论区；
 *   2. DOM 拿不到地址时，回落到原生 shouldInterceptRequest 嗅探到的真实媒体地址
 *      （覆盖 MSE / hls.js / shadow DOM / 无 src 的情况）；
 *   3. 最后才是笔记主区域的图片，排除评论区头像、图标。
 *
 * 失败时不再笼统提示「未找到可下载图片」，而是带上诊断信息，方便定位。
 */
(function () {
    try {
        var bridge = window.RudaNativeBridge;
        if (!bridge) {
            return;
        }

        var COMMENT_SELECTOR = '.comment-item,.comment-item-container,.comment-container,.comments-container,.comment-list,.parent-comment,.reply-container,.comment-detail,[class*="comment-item"],[class*="comment-list"],[class*="comment-container"],[class*="reply-container"]';
        var IMAGE_SELECTOR = '#noteContainer .note-slider-img,#noteContainer .media-container img,.note-detail .note-slider-img,.note-detail .media-container img,.note-slider .note-slider-img,.note-slider img,.media-container img,.note-container img,.note-slider-img';

        function log(text) {
            try { bridge.log(String(text)); } catch (e) { }
        }

        function inComment(node) {
            try { return !!(node && node.closest && node.closest(COMMENT_SELECTOR)); } catch (e) { return false; }
        }

        function rectOf(el) {
            try { return el.getBoundingClientRect(); } catch (e) { return null; }
        }

        function visibleArea(el) {
            var r = rectOf(el);
            if (!r || r.width < 2 || r.height < 2) { return 0; }
            var w = Math.min(r.right, window.innerWidth || 0) - Math.max(r.left, 0);
            var h = Math.min(r.bottom, window.innerHeight || 0) - Math.max(r.top, 0);
            return Math.max(0, w) * Math.max(0, h);
        }

        /* 收集当前文档、shadow root 以及同源 iframe 里的全部 video 元素 */
        function collectVideos() {
            var found = [];
            function push(video) {
                if (video && video.tagName === 'VIDEO' && found.indexOf(video) < 0) {
                    found.push(video);
                }
            }
            function walk(root, depth) {
                if (!root || depth > 4 || !root.querySelectorAll) { return; }
                var videos = [];
                try { videos = root.querySelectorAll('video'); } catch (e) { return; }
                for (var i = 0; i < videos.length; i++) { push(videos[i]); }
                var nodes = [];
                try { nodes = root.querySelectorAll('*'); } catch (e) { nodes = []; }
                for (var j = 0; j < nodes.length; j++) {
                    var node = nodes[j];
                    if (node.shadowRoot) { walk(node.shadowRoot, depth + 1); }
                    if (node.tagName === 'IFRAME') {
                        try {
                            if (node.contentDocument) { walk(node.contentDocument, depth + 1); }
                        } catch (e) { }
                    }
                }
            }
            walk(document, 0);
            return found;
        }

        function sourceOf(video) {
            var src = '';
            try { src = video.currentSrc || video.src || ''; } catch (e) { }
            if (!src && video.querySelector) {
                var source = video.querySelector('source');
                if (source) { src = source.src || source.getAttribute('src') || ''; }
            }
            return String(src || '');
        }

        /* 笔记主视频：可见、不在评论区，优先面积大且正在播放的 */
        function pickVideo() {
            var videos = collectVideos();
            var best = null;
            var bestScore = -1;
            for (var i = 0; i < videos.length; i++) {
                var video = videos[i];
                if (inComment(video)) { continue; }
                var r = rectOf(video);
                if (!r || r.width < 60 || r.height < 60) { continue; }
                var area = visibleArea(video);
                if (area <= 0) { continue; }
                var center = Math.abs((r.left + r.right) / 2 - (window.innerWidth || 0) / 2);
                var score = area * 10 + (video.paused ? 0 : 100000) - center;
                if (score > bestScore) { bestScore = score; best = video; }
            }
            if (best) { return best; }
            var current = window.__rudaCurrentVideo;
            if (current && current.tagName === 'VIDEO' && !inComment(current) && visibleArea(current) > 0) {
                return current;
            }
            return null;
        }

        function imageSource(img) {
            if (!img || inComment(img)) { return ''; }
            var src = img.currentSrc || img.src || '';
            if (!src || src.indexOf('data:') === 0 || src.indexOf('blob:') === 0) {
                src = img.getAttribute('data-src') || img.getAttribute('data-original') || img.getAttribute('data-lazy-src') || '';
            }
            if (src && src.indexOf('//') === 0) { src = 'https:' + src; }
            return src && src.indexOf('http') === 0 ? src : '';
        }

        function collectNoteImages() {
            var nodes = [];
            try { nodes = document.querySelectorAll(IMAGE_SELECTOR); } catch (e) { nodes = []; }
            var result = [];
            var seen = {};
            for (var i = 0; i < nodes.length; i++) {
                var img = nodes[i];
                if (inComment(img)) { continue; }
                var url = imageSource(img);
                var raw = img.currentSrc || img.src || img.getAttribute('data-src') || '';
                if (!url && !raw) { continue; }
                var key = url || raw;
                if (seen[key]) { continue; }
                var cls = String(img.className || '') + ' ' + String(img.parentElement && img.parentElement.className || '');
                if (/avatar|icon|emoji|logo|badge/i.test(cls)) { continue; }
                var w = img.naturalWidth || img.width || 0;
                var h = img.naturalHeight || img.height || 0;
                var slider = /note-slider-img/.test(cls);
                if (!slider && (w < 200 || h < 200)) { continue; }
                seen[key] = 1;
                result.push({ img: img, url: url, raw: String(raw || '') });
                if (result.length >= 30) { break; }
            }
            return result;
        }

        function pickImage(list) {
            if (!list || !list.length) { return null; }
            var best = null;
            var bestScore = -1;
            for (var i = 0; i < list.length; i++) {
                var img = list[i].img;
                var r = rectOf(img);
                var center = r ? Math.abs((r.left + r.right) / 2 - (window.innerWidth || 0) / 2) : 0;
                var score = visibleArea(img) * 1000 - center + (list[i].url ? 1 : 0);
                if (score > bestScore) { bestScore = score; best = list[i]; }
            }
            return best || list[0];
        }

        function fileName(ext) {
            var title = String(document.title || 'ruda').replace(/[\\/:*?"<>|]/g, '_');
            if (title.length > 80) { title = title.slice(0, 80); }
            return title + ext;
        }

        function startBlob(url, name, mime) {
            if (window.__rudaStartBlobTransfer) {
                try { window.__rudaStartBlobTransfer(url, name, mime); return true; } catch (e) { }
            }
            try { bridge.downloadCurrentVideo(url, name); return true; } catch (e) { return false; }
        }

        function downloadVideo(url, name) {
            if (!url) { return false; }
            if (url.indexOf('blob:') === 0 || url.indexOf('data:') === 0) {
                return startBlob(url, name, 'video/mp4');
            }
            try { bridge.downloadMedia(url, name, 'video/mp4'); return true; } catch (e) { return false; }
        }

        function downloadImageViaCanvas(item) {
            var img = item && item.img;
            if (!img) { return false; }
            var w = img.naturalWidth || img.width || 0;
            var h = img.naturalHeight || img.height || 0;
            if (w < 2 || h < 2) { return false; }
            try {
                var canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                var ctx = canvas.getContext('2d');
                if (!ctx) { return false; }
                ctx.drawImage(img, 0, 0, w, h);
                canvas.toBlob(function (blob) {
                    if (!blob || blob.size <= 0) {
                        try { bridge.onNoteMediaEmpty(diagnostics()); } catch (e) { }
                        return;
                    }
                    var url = URL.createObjectURL(blob);
                    startBlob(url, fileName('.jpg'), blob.type || 'image/jpeg');
                    setTimeout(function () { try { URL.revokeObjectURL(url); } catch (e) { } }, 300000);
                }, 'image/jpeg', 0.95);
                return true;
            } catch (e) {
                return false;
            }
        }

        function diagnostics() {
            var videos = collectVideos();
            var info = {
                url: String(location.href || '').slice(0, 140),
                videos: document.querySelectorAll('video').length,
                shadowVideos: videos.length,
                withSrc: 0,
                sample: ''
            };
            for (var i = 0; i < videos.length; i++) {
                var src = sourceOf(videos[i]);
                if (!src) { continue; }
                info.withSrc++;
                if (!info.sample) {
                    var r = rectOf(videos[i]);
                    info.sample = src.slice(0, 48) + ' cls=' + String(videos[i].className || '').slice(0, 40)
                        + ' rect=' + (r ? Math.round(r.width) + 'x' + Math.round(r.height) : 'na');
                }
            }
            info.noteImages = collectNoteImages().length;
            try { return JSON.stringify(info); } catch (e) { return '{}'; }
        }

        function reportEmpty() {
            var diag = diagnostics();
            log('floating empty ' + diag);
            try { bridge.onNoteMediaEmpty(diag); } catch (e) {
                try { bridge.onNoteImagesEmpty(); } catch (e2) { }
            }
        }

        window.__rudaFloatingDownload = function () {
            try {
                var video = pickVideo();
                var images = null;
                if (video) {
                    var src = sourceOf(video);
                    log('floating video src=' + (src ? src.slice(0, 60) : 'none'));
                    if (downloadVideo(src, fileName('.mp4'))) { return; }
                } else {
                    /* 页面上完全没有主视频元素：大概率是图文笔记，先走图片 */
                    images = collectNoteImages();
                    log('floating image note images=' + images.length);
                    if (images.length) {
                        var image = pickImage(images);
                        if (image && image.url) {
                            try { bridge.downloadMedia(image.url, fileName('.jpg'), 'image/jpeg'); return; } catch (e) { }
                        }
                        if (image && downloadImageViaCanvas(image)) { return; }
                    }
                }
                /* DOM 没有可用地址（MSE / hls.js / shadow DOM）：用原生嗅探到的媒体地址 */
                if (bridge.downloadCapturedNoteVideo) {
                    try {
                        if (bridge.downloadCapturedNoteVideo(fileName('.mp4'))) {
                            log('floating captured video');
                            return;
                        }
                    } catch (e) { }
                }
                if (images == null) { images = collectNoteImages(); }
                log('floating images=' + images.length);
                var item = pickImage(images);
                if (!item) { reportEmpty(); return; }
                if (item.url) {
                    log('floating image http');
                    try { bridge.downloadMedia(item.url, fileName('.jpg'), 'image/jpeg'); return; } catch (e) { }
                }
                log('floating image canvas');
                if (!downloadImageViaCanvas(item)) { reportEmpty(); }
            } catch (e) {
                try { bridge.onJsError('floating download: ' + String(e && e.message || e), location.href, 0); } catch (e2) { }
                reportEmpty();
            }
        };

        window.__rudaDownloadCurrentNoteImage = window.__rudaFloatingDownload;

        window.__rudaDownloadNoteImages = function () {
            try {
                var images = collectNoteImages();
                var urls = [];
                var seen = {};
                for (var i = 0; i < images.length; i++) {
                    var url = images[i].url;
                    if (!url || seen[url]) { continue; }
                    seen[url] = 1;
                    urls.push(url);
                    if (urls.length >= 30) { break; }
                }
                if (urls.length) {
                    bridge.downloadNoteImages(JSON.stringify(urls));
                } else {
                    bridge.onNoteImagesEmpty();
                }
            } catch (e) {
                try { bridge.onNoteImagesEmpty(); } catch (e2) { }
            }
        };

        window.__rudaDownloadGuardReady = true;
        log('download guard ready');
    } catch (e) {
        try {
            window.RudaNativeBridge.onJsError('download guard: ' + String(e && e.message || e), location.href, 0);
        } catch (e2) { }
    }
})();

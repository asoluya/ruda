            package com.ruda.app;

            import java.util.regex.Matcher;
            import java.util.regex.Pattern;

            /* JADX INFO: loaded from: classes.dex */
/* 10 */    public final class UpdateConfig {

                /* 1.6.12: 更新配置地址（Gitee 原始文件，路径空格用 %20） */
                public static final String CONFIG_URL =
                        "https://gitee.com/xstxd/bataview-config/raw/master/update%20pop%20up.json";

                public final String latestVersion;
                public final String notice;
                public final String downloadUrl;

/* 11 */        private UpdateConfig(String latestVersion, String notice, String downloadUrl) {
/* 13 */            this.latestVersion = latestVersion == null ? "" : latestVersion;
/* 14 */            this.notice = notice == null ? "" : notice;
                    this.downloadUrl = downloadUrl == null ? "" : downloadUrl;
                }

                public boolean hasNotice() {
                    return !this.notice.isEmpty();
                }

                public boolean hasDownloadUrl() {
                    return !this.downloadUrl.isEmpty();
                }

                /* 远端配置是手改的 JSON，经常出现缺右引号、值里裸换行、字段名拼错，
                   这里先按规范 JSON 取值，取不到再退回逐字段宽松解析 */
/* 18 */        public static UpdateConfig parse(String raw) {
                    String text = raw == null ? "" : raw;
                    String latest = lookup(text, "latestVer", "latestVersion", "version", "ver");
                    String notice = lookup(text, "notice", "txet", "text", "content", "description", "desc");
                    String download = lookup(text, "downloadUrl", "download_url", "download", "url", "link");
                    return new UpdateConfig(latest.trim(), notice.trim(), normalizeUrl(download));
                }

                private static String lookup(String text, String... keys) {
                    for (String key : keys) {
                        String value = quotedValue(text, key);
                        if (!value.isEmpty()) {
                            return value;
                        }
                    }
                    for (String key : keys) {
                        String value = looseValue(text, key);
                        if (!value.isEmpty()) {
                            return value;
                        }
                    }
                    return "";
                }

                /* 只有闭合引号后紧跟 , 或 } 才算合法字符串，避免把下一行的键名吃进来 */
                private static String quotedValue(String text, String key) {
                    Matcher matcher = Pattern.compile(
                            "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"(?=\\s*[,}])")
                            .matcher(text);
                    if (matcher.find()) {
                        return unescape(matcher.group(1));
                    }
                    return "";
                }

                private static String looseValue(String text, String key) {
                    Matcher matcher = Pattern.compile(
                            "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"?([^\"\\r\\n]*)")
                            .matcher(text);
                    if (!matcher.find()) {
                        return "";
                    }
                    String value = matcher.group(1).trim();
                    while (value.endsWith(",") || value.endsWith("，")) {
                        value = value.substring(0, value.length() - 1).trim();
                    }
                    return value;
                }

                private static String unescape(String value) {
                    return value.replace("\\n", "\n")
                            .replace("\\r", "")
                            .replace("\\\"", "\"");
                }

                private static String normalizeUrl(String url) {
                    String value = url == null ? "" : url.trim();
                    if (value.isEmpty()) {
                        return "";
                    }
                    String lower = value.toLowerCase(java.util.Locale.ROOT);
                    if (lower.startsWith("http://") || lower.startsWith("https://")) {
                        return value;
                    }
                    return "https://" + value;
                }
            }

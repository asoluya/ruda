package com.ruda.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebStorage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.0.16 多账号：每个账号保存一份 Cookie 快照。
 * 切换时先清空 CookieManager 与 WebStorage（localStorage / IndexedDB），
 * 再逐个注入目标账号的 Cookie，最后重载首页——各账号登录态互不污染。
 * 元数据存在 ruda_prefs 的 multi_account_v1（JSON 数组）。
 */
public final class AccountStore {
    private static final String PREFS = "ruda_prefs";
    private static final String KEY_DATA = "multi_account_v1";
    private static final String KEY_CURRENT = "multi_account_current_v1";
    private static final String KEY_APPLIED = "multi_account_applied_v1";
    /** 抓取 / 注入 Cookie 的锚点地址（小红书主域与常用子域） */
    private static final String[] COOKIE_URLS = {
            "https://www.xiaohongshu.com",
            "https://www.xiaohongshu.com/explore",
            "https://edith.xiaohongshu.com",
            "https://so.xiaohongshu.com",
            "https://xiaohongshu.com"
    };

    public static final class Account {
        public String id = "";
        public String name = "";
        /** 每项 {锚点 URL, Cookie 串}，Cookie 串形如 "a=1; b=2" */
        public final List<String[]> cookies = new ArrayList<>();
    }

    private AccountStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, 0);
    }

    public static String getCurrentId(Context context) {
        return prefs(context).getString(KEY_CURRENT, "");
    }

    public static void setCurrentId(Context context, String id) {
        prefs(context).edit().putString(KEY_CURRENT, id).apply();
    }

    /** 实际已经注入 WebView 的账号；由 MainActivity 在切换完成后写入，防止重复捕获串号 */
    public static String getAppliedId(Context context) {
        return prefs(context).getString(KEY_APPLIED, "");
    }

    public static void setAppliedId(Context context, String id) {
        prefs(context).edit().putString(KEY_APPLIED, id).apply();
    }

    public static List<Account> load(Context context) {
        List<Account> list = new ArrayList<>();
        String raw = prefs(context).getString(KEY_DATA, "");
        if (raw == null || raw.isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Account a = new Account();
                a.id = o.optString("id", "");
                a.name = o.optString("name", "");
                JSONArray cs = o.optJSONArray("cookies");
                if (cs != null) {
                    for (int j = 0; j < cs.length(); j++) {
                        JSONObject e = cs.optJSONObject(j);
                        if (e == null) {
                            continue;
                        }
                        a.cookies.add(new String[]{e.optString("u", ""), e.optString("v", "")});
                    }
                }
                if (!a.id.isEmpty()) {
                    list.add(a);
                }
            }
        } catch (Exception e) {
            AppLog.e("Account", "load failed", e);
        }
        return list;
    }

    public static void save(Context context, List<Account> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Account a : list) {
                JSONObject o = new JSONObject();
                o.put("id", a.id);
                o.put("name", a.name);
                JSONArray cs = new JSONArray();
                for (String[] e : a.cookies) {
                    JSONObject c = new JSONObject();
                    c.put("u", e[0]);
                    c.put("v", e[1]);
                    cs.put(c);
                }
                o.put("cookies", cs);
                arr.put(o);
            }
            prefs(context).edit().putString(KEY_DATA, arr.toString()).apply();
        } catch (Exception e) {
            AppLog.e("Account", "save failed", e);
        }
    }

    public static Account find(List<Account> list, String id) {
        if (id == null) {
            return null;
        }
        for (Account a : list) {
            if (id.equals(a.id)) {
                return a;
            }
        }
        return null;
    }

    public static Account add(Context context, List<Account> list, String name) {
        Account a = new Account();
        a.id = "acc_" + System.currentTimeMillis();
        a.name = name;
        list.add(a);
        save(context, list);
        return a;
    }

    public static void remove(Context context, List<Account> list, String id) {
        Account a = find(list, id);
        if (a != null) {
            list.remove(a);
            save(context, list);
        }
    }

    public static void rename(Context context, List<Account> list, String id, String name) {
        Account a = find(list, id);
        if (a != null && name != null && !name.trim().isEmpty()) {
            a.name = name.trim();
            save(context, list);
        }
    }

    /** 把当前 WebView 的 Cookie 存进指定账号（覆盖该账号旧快照） */
    public static void capture(Context context, List<Account> list, String id) {
        Account a = find(list, id);
        if (a == null) {
            return;
        }
        a.cookies.clear();
        try {
            CookieManager cm = CookieManager.getInstance();
            for (String url : COOKIE_URLS) {
                String v = cm.getCookie(url);
                if (v != null && !v.isEmpty()) {
                    a.cookies.add(new String[]{url, v});
                }
            }
        } catch (Exception e) {
            AppLog.e("Account", "capture failed", e);
        }
        save(context, list);
        AppLog.i("Account", "capture " + a.name + " anchors=" + a.cookies.size());
    }

    /** 清空 Cookie / WebStorage → 注入目标账号快照 → 主线程回调里由调用方重载页面 */
    public static void apply(Context context, final List<Account> list, final String id,
                             final Runnable onDone) {
        final CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.removeAllCookies(new ValueCallback<Boolean>() {
            @Override
            public void onReceiveValue(Boolean ok) {
                /* 回调线程不保证是主线程，统一切回主线程再做注入和清理 */
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        Account a = find(list, id);
                        int n = 0;
                        if (a != null) {
                            for (String[] e : a.cookies) {
                                String[] pairs = e[1].split(";");
                                for (String pair : pairs) {
                                    String p = pair.trim();
                                    int eq = p.indexOf('=');
                                    if (eq <= 0) {
                                        continue;
                                    }
                                    String name = p.substring(0, eq).trim();
                                    if (name.isEmpty() || name.startsWith("$")) {
                                        continue;
                                    }
                                    if ("path".equalsIgnoreCase(name)
                                            || "domain".equalsIgnoreCase(name)
                                            || "expires".equalsIgnoreCase(name)
                                            || "max-age".equalsIgnoreCase(name)
                                            || "secure".equalsIgnoreCase(name)
                                            || "httponly".equalsIgnoreCase(name)
                                            || "samesite".equalsIgnoreCase(name)) {
                                        continue;
                                    }
                                    try {
                                        cm.setCookie(e[0], p);
                                        n++;
                                    } catch (Exception ex) {
                                        AppLog.e("Account", "setCookie failed", ex);
                                    }
                                }
                            }
                        }
                        cm.flush();
                        try {
                            WebStorage.getInstance().deleteAllData();
                        } catch (Exception ex) {
                            AppLog.e("Account", "clear webstorage failed", ex);
                        }
                        AppLog.i("Account", "apply " + id + " cookies=" + n);
                        if (onDone != null) {
                            onDone.run();
                        }
                    }
                });
            }
        });
    }
}

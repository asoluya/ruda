            package com.ruda.app;

            import android.net.Uri;
            import java.io.File;
            import java.util.ArrayList;
            import java.util.List;
            
            /* JADX INFO: loaded from: classes.dex */
/* 25 */    public final class DownloadStore {
                private static final List<Item> ITEMS = new ArrayList();
                private static long nextId = 1;

                public enum Status {
                    RUNNING,
                    SUCCESS,
                    FAILED
                }

/* 26 */        public static final class Item {
                    public volatile long bytes;
                    public volatile String error;
                    public volatile File file;
                    public final long id;
                    public final String mimeType;
                    public final String name;
                    public volatile long total;
                    public volatile Uri uri;
                    public volatile Status status = Status.RUNNING;
                    public final long createdAt = System.currentTimeMillis();

/* 27 */            Item(long j, String str, String str2) {
/* 29 */                this.id = j;
/* 30 */                this.name = str;
/* 31 */                this.mimeType = str2;
                    }
                }

/* 38 */        private DownloadStore() {
                }

/* 42 */        public static synchronized Item create(String str, String str2) {
                    Item item;
                    long j = nextId;
                    nextId = 1 + j;
/* 43 */            item = new Item(j, str, str2);
/* 44 */            ITEMS.add(0, item);
/* 45 */            AppLog.i("Store", "create id=" + item.id + " name=" + str + " mime=" + str2);
/* 46 */            while (ITEMS.size() > 50) {
/* 47 */                ITEMS.remove(ITEMS.size() - 1);
                    }
                    return item;
                }

/* 52 */        public static void update(Item item, long j, long j2) {
/* 53 */            if (item != null) {
/* 54 */                item.bytes = j;
/* 55 */                item.total = j2;
                    }
                }

/* 59 */        public static void success(Item item, Uri uri, File file) {
/* 60 */            if (item == null) {
/* 61 */                return;
                    }
/* 63 */            item.uri = uri;
/* 64 */            item.file = file;
/* 65 */            item.status = Status.SUCCESS;
/* 66 */            AppLog.i("Store", "success id=" + item.id + " name=" + item.name);
                }

/* 69 */        public static void failed(Item item, String str) {
/* 70 */            if (item == null) {
/* 71 */                return;
                    }
/* 73 */            item.error = str;
/* 74 */            item.status = Status.FAILED;
/* 75 */            AppLog.e("Store", "failed id=" + item.id + " name=" + item.name + " error=" + str, null);
                }

/* 78 */        public static synchronized List<Item> snapshot() {
/* 79 */            return new ArrayList(ITEMS);
                }

/* 82 */        public static synchronized void remove(Item item) {
/* 83 */            if (item != null) {
                        if (ITEMS.remove(item)) {
/* 84 */                    AppLog.i("Store", "remove id=" + item.id + " name=" + item.name);
                        }
                    }
                }
            }

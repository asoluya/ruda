            package com.ruda.app;

            import android.content.Context;
            import android.content.pm.PackageInfo;
            import android.net.Uri;
            import android.os.Build;
            import java.io.BufferedWriter;
            import java.io.File;
            import java.io.FileInputStream;
            import java.io.FileOutputStream;
            import java.io.FileWriter;
            import java.io.IOException;
            import java.io.Writer;
            import java.text.SimpleDateFormat;
            import java.util.Date;
            import java.util.Locale;
            import java.util.concurrent.LinkedBlockingQueue;
            import java.util.concurrent.TimeUnit;

            /* JADX INFO: loaded from: classes.dex */
/* 20 */    public final class AppLog {
                private static final Object LOCK = new Object();
                private static final long MAX_LOG_SIZE = 1048576;
                /** 单批写入上限，避免后台线程长时间不响应新日志 */
                private static final int MAX_BATCH = 256;

                private static volatile boolean initialized;
                private static File logFile;

                /** 日志队列：调用方只入队，绝不触碰磁盘（1.6.21 性能优化） */
                private static final LinkedBlockingQueue<Record> QUEUE = new LinkedBlockingQueue<>(4096);
                private static Thread writerThread;
                /** 2.0.2：已入队但未写盘的条数，flush() 用它判断是否真的写完了 */
                private static final java.util.concurrent.atomic.AtomicInteger PENDING =
                        new java.util.concurrent.atomic.AtomicInteger();
                /** 2.0.2：队列满被丢弃的条数（原来静默丢弃，无法察觉） */
                private static final java.util.concurrent.atomic.AtomicInteger DROPPED =
                        new java.util.concurrent.atomic.AtomicInteger();

                private static final class Record {
                    final String level;
                    final String tag;
                    final String message;
                    final Throwable throwable;
                    final long time;

                    Record(String level, String tag, String message, Throwable throwable) {
                        this.level = level;
                        this.tag = tag;
                        this.message = message;
                        this.throwable = throwable;
                        this.time = System.currentTimeMillis();
                    }
                }

/* 21 */        private AppLog() {
                }

/* 25 */        public static void init(Context context) {
                    if (initialized) {
                        return;
                    }
                    synchronized (LOCK) {
/* 27 */                if (initialized) {
                            return;
                        }
/* 31 */                File dir = new File(context.getApplicationContext().getFilesDir(), "logs");
/* 32 */                if (!dir.exists() && !dir.mkdirs()) {
/* 33 */                    dir = context.getApplicationContext().getFilesDir();
                        }
/* 35 */                logFile = new File(dir, "ruda.log");
/* 44 */                initialized = true;
                        startWriter();
                    }
                    /* 版本信息要读 PackageManager（binder 调用），挪到后台线程补写 */
                    final Context app = context.getApplicationContext();
                    Thread header = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            String name = "unknown";
                            long code = 0L;
                            try {
                                PackageInfo info = app.getPackageManager()
                                        .getPackageInfo(app.getPackageName(), 0);
                                name = info.versionName;
                                if (Build.VERSION.SDK_INT >= 28) {
                                    code = info.getLongVersionCode();
                                } else {
                                    code = info.versionCode;
                                }
                            } catch (Exception ignored) {
                            }
                            i("App", "start version=" + name + " (" + code + ")"
                                    + " android=" + Build.VERSION.RELEASE
                                    + " device=" + Build.MANUFACTURER + " " + Build.MODEL);
                        }
                    }, "ruda-log-meta");
                    header.setDaemon(true);
                    header.setPriority(Thread.MIN_PRIORITY);
                    header.start();
                }

                private static void startWriter() {
                    if (writerThread != null) {
                        return;
                    }
                    Thread thread = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            Writer writer = null;
                            long written = 0L;
                            SimpleDateFormat format =
                                    new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT);
                            while (true) {
                                Record first;
                                try {
                                    first = QUEUE.poll(1000L, TimeUnit.MILLISECONDS);
                                } catch (InterruptedException e) {
                                    return;
                                }
                                if (first == null) {
                                    if (writer != null) {
                                        try {
                                            writer.flush();
                                        } catch (IOException ignored) {
                                        }
                                    }
                                    continue;
                                }
                                /* 单批处理整体兜底：写盘线程不能因为任何异常退出，
                                   否则后续日志会静默堆在队列里 */
                                try {
                                    if (writer == null) {
                                        writer = openWriter();
                                        if (writer == null) {
                                            QUEUE.clear();
                                            PENDING.set(0);
                                            continue;
                                        }
                                        written = logFile.length();
                                    }
                                    Record record = first;
                                    int count = 0;
                                    while (record != null) {
                                        String line = format(record, format);
                                        try {
                                            writer.write(line);
                                            written += line.length();
                                            PENDING.decrementAndGet();
                                        } catch (IOException e) {
                                            closeQuietly(writer);
                                            writer = null;
                                            break;
                                        }
                                        if (written > MAX_LOG_SIZE) {
                                            closeQuietly(writer);
                                            writer = null;
                                            rotate();
                                            written = 0L;
                                            break;
                                        }
                                        count++;
                                        if (count >= MAX_BATCH) {
                                            break;
                                        }
                                        record = QUEUE.poll();
                                    }
                                    if (writer != null) {
                                        try {
                                            writer.flush();
                                        } catch (IOException ignored) {
                                        }
                                    }
                                } catch (Throwable t) {
                                    if (writer != null) {
                                        closeQuietly(writer);
                                        writer = null;
                                    }
                                }
                            }
                        }
                    }, "ruda-log");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    thread.start();
                    writerThread = thread;
                }

                private static void closeQuietly(Writer writer) {
                    try {
                        writer.close();
                    } catch (IOException ignored) {
                    }
                }

                private static Writer openWriter() {
                    try {
                        return new BufferedWriter(new FileWriter(logFile, true), 8192);
                    } catch (IOException e) {
                        return null;
                    }
                }

                private static void rotate() {
                    try {
                        if (logFile == null) {
                            return;
                        }
                        File old = new File(logFile.getParentFile(), "ruda.old.log");
                        if (old.exists()) {
                            old.delete();
                        }
                        logFile.renameTo(old);
                        logFile = new File(logFile.getParentFile(), "ruda.log");
                    } catch (Exception ignored) {
                    }
                }

                private static String format(Record record, SimpleDateFormat format) {
                    StringBuilder builder = new StringBuilder(96);
                    builder.append(format.format(new Date(record.time)))
                            .append(' ').append(record.level)
                            .append('/').append(record.tag)
                            .append(" [").append(Thread.currentThread().getName()).append("] ");
                    if (record.message != null) {
                        builder.append(record.message);
                    }
                    if (record.throwable != null) {
                        builder.append(" | ").append(record.throwable);
                    }
                    builder.append('\n');
                    return builder.toString();
                }

/* 65 */        public static void i(String str, String str2) {
/* 66 */            enqueue("I", str, str2, null);
                }

/* 69 */        public static void e(String str, String str2, Throwable th) {
/* 70 */            enqueue("E", str, str2, th);
                }

                private static void enqueue(String level, String tag, String message, Throwable th) {
                    if (!initialized || logFile == null) {
                        return;
                    }
                    if (QUEUE.offer(new Record(level, tag, message, th))) {
                        PENDING.incrementAndGet();
                    } else {
                        DROPPED.incrementAndGet();
                    }
                }

                /** 2.0.2：日志被丢弃的条数，0 表示一条没丢 */
                public static int droppedCount() {
                    return DROPPED.get();
                }

                /** 导出日志前把队列写盘（最多等约 460ms，超时也返回，不长时间占用调用方线程） */
                public static void flush() {
                    if (!initialized || logFile == null) {
                        return;
                    }
                    /* 2.0.2：导出前把「因队列满被丢弃」的条数写一条汇总，避免静默丢日志 */
                    int dropped = DROPPED.getAndSet(0);
                    if (dropped > 0) {
                        enqueue("W", "Log", "dropped " + dropped + " entries (queue full)", null);
                    }
                    /* 2.0.2：等「已入队未写盘」的条数归零，而不是只看队列是否为空
                       （队列空但 writer 还在缓冲区里，原实现会漏掉最后几条） */
                    long deadline = System.currentTimeMillis() + 400L;
                    while (PENDING.get() > 0 && System.currentTimeMillis() < deadline) {
                        try {
                            Thread.sleep(15L);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                    try {
                        Thread.sleep(60L);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }

/* 73 */        public static String safeUrl(String str) {
/* 74 */            if (str == null) {
/* 75 */                return "null";
                    }
/* 77 */            if (str.startsWith("data:")) {
                        return str.length() > 80 ? str.substring(0, 80) + "..." : str;
                    }
                    try {
/* 81 */                Uri uri = Uri.parse(str);
/* 82 */                String scheme = uri.getScheme();
/* 83 */                String host = uri.getHost();
/* 84 */                String path = uri.getPath();
/* 85 */                if (scheme != null && host != null) {
/* 86 */                    StringBuilder sbAppend = new StringBuilder().append(scheme).append("://").append(host);
                            if (path == null) {
                                path = "";
                            }
                            return sbAppend.append(path).toString();
                        }
                    } catch (Exception e) {
                    }
/* 90 */            int iIndexOf = str.indexOf(63);
/* 91 */            int iIndexOf2 = str.indexOf(35);
/* 92 */            int length = str.length();
/* 93 */            if (iIndexOf >= 0) {
/* 94 */                length = Math.min(length, iIndexOf);
                    }
/* 96 */            if (iIndexOf2 >= 0) {
/* 97 */                length = Math.min(length, iIndexOf2);
                    }
/* 99 */            String strSubstring = str.substring(0, length);
                    return strSubstring.length() > 180 ? strSubstring.substring(0, 180) + "..." : strSubstring;
                }

/* 103 */       public static File createExportFile(Context context) {
/* 104 */           File file = new File(context.getCacheDir(), "ruda-log-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
                    if (!initialized || logFile == null) {
                        init(context);
                    }
                    flush();
                    synchronized (LOCK) {
/* 111 */               if (logFile == null || !logFile.exists()) {
/* 112 */                   init(context);
                        }
                        try (FileInputStream input = new FileInputStream(logFile);
                             FileOutputStream output = new FileOutputStream(file)) {
                            byte[] buffer = new byte[8192];
                            int count;
                            while ((count = input.read(buffer)) != -1) {
                                output.write(buffer, 0, count);
                            }
                        } catch (Exception e) {
                            try (FileWriter writer = new FileWriter(file, true)) {
/* 125 */                       writer.write("导出日志失败: " + e + "\n");
                            } catch (Exception e2) {
                            }
                        }
                    }
/* 130 */           return file;
                }
            }

            package com.ruda.app;

            import android.content.ContentProvider;
            import android.content.ContentValues;
            import android.content.Context;
            import android.database.Cursor;
            import android.net.Uri;
            import android.os.ParcelFileDescriptor;
            import java.io.File;
            
            /* JADX INFO: loaded from: classes.dex */
/* 14 */    public class LogFileProvider extends ContentProvider {
/* 15 */        public static Uri getUriForFile(Context context, File file) {
/* 16 */            String authority = context.getPackageName() + ".logs";
                    return Uri.parse("content://" + authority + "/" + Uri.encode(file.getName()));
                }

                @Override // android.content.ContentProvider
/* 20 */        public boolean onCreate() {
/* 21 */            return true;
                }

                @Override // android.content.ContentProvider
/* 25 */        public ParcelFileDescriptor openFile(Uri uri, String str) {
                    String lastPathSegment;
/* 26 */            Context context = getContext();
/* 31 */            if (context == null || (lastPathSegment = uri.getLastPathSegment()) == null) {
/* 27 */                return null;
                    }
                    try {
/* 35 */                File cacheDir = context.getCacheDir();
/* 36 */                File file = new File(cacheDir, lastPathSegment);
/* 38 */                if (!file.getCanonicalPath().startsWith(cacheDir.getCanonicalPath() + File.separator)) {
/* 27 */                    return null;
                        }
/* 41 */                return ParcelFileDescriptor.open(file, 268435456);
                    } catch (Exception e) {
/* 27 */                return null;
                    }
                }

                @Override // android.content.ContentProvider
/* 50 */        public String getType(Uri uri) {
/* 51 */            return "text/plain";
                }

                @Override // android.content.ContentProvider
/* 60 */        public Cursor query(Uri uri, String[] strArr, String str, String[] strArr2, String str2) {
/* 61 */            return null;
                }

                @Override // android.content.ContentProvider
/* 65 */        public Uri insert(Uri uri, ContentValues contentValues) {
/* 66 */            return null;
                }

                @Override // android.content.ContentProvider
/* 70 */        public int delete(Uri uri, String str, String[] strArr) {
/* 71 */            return 0;
                }

                @Override // android.content.ContentProvider
/* 79 */        public int update(Uri uri, ContentValues contentValues, String str, String[] strArr) {
/* 80 */            return 0;
                }
            }

package com.yrandev.gtavbr;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Dedicated, un-obfuscated ContentProvider that safely serves downloaded launcher APKs
 * from files/updates/ to Android's PackageInstaller via content://com.playgta5.launcher.updatefiles/<name>.apk
 */
public class ApkUpdateProvider extends ContentProvider {

    public static final String AUTHORITY = "com.playgta5.launcher.updatefiles";

    public static Uri uriForApk(File apkFile) {
        return new Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(apkFile.getName())
            .build();
    }

    private File resolveApk(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null || uri == null) throw new FileNotFoundException("Invalid context/uri");
        String name = uri.getLastPathSegment();
        if (name == null || name.isEmpty() || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("Invalid apk name");
        }
        File ext = ctx.getExternalFilesDir(null);
        if (ext != null) {
            File f = new File(new File(ext, "updates"), name);
            if (f.exists() && f.isFile()) return f;
        }
        File intl = ctx.getFilesDir();
        if (intl != null) {
            File f = new File(new File(intl, "updates"), name);
            if (f.exists() && f.isFile()) return f;
        }
        throw new FileNotFoundException("APK not found: " + name);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolveApk(uri);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File f = resolveApk(uri);
            String[] cols = (projection != null && projection.length > 0)
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            Object[] vals = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) vals[i] = f.getName();
                else if (OpenableColumns.SIZE.equals(cols[i])) vals[i] = f.length();
                else vals[i] = null;
            }
            MatrixCursor mc = new MatrixCursor(cols, 1);
            mc.addRow(vals);
            return mc;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}

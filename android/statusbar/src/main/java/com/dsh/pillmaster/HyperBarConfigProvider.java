package com.dsh.pillmaster;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/** Exposes the unified status-icon config to SystemUI without requiring /data/system file access. */
public final class HyperBarConfigProvider extends ContentProvider {
    public static final String AUTHORITY = "io.github.hypertoolspro.hyperbar.config";
    private static final String PREFS = "hyperbar_combined";

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        String json = "";
        try {
            Context c = getContext();
            if (c != null) {
                json = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getString("config", "");
            }
        } catch (Throwable ignored) {
        }
        MatrixCursor out = new MatrixCursor(new String[]{"json"});
        out.addRow(new Object[]{json});
        return out;
    }

    @Override public String getType(Uri uri) { return "vnd.android.cursor.item/vnd.dsh.hyperbar.config"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}

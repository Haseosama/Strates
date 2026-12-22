package com.haseosama.strates;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** Boîte de dépôt en écriture seule pour Strates Relais, protégée par une permission de signature. */
public class Feed extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Uri insert(Uri u, ContentValues v) {
        Store db = Store.get(getContext());
        boolean ok = db.addFeed(v);
        if (ok) {
            Capture.saveIcon(getContext(), db, v.getAsString("pkg"));
            Capture.changed();
        }
        return ok ? u : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String n = Store.image(u.getLastPathSegment() == null ? "" : u.getLastPathSegment());
        if (n.isEmpty() || !mode.startsWith("w")) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(new File(Store.get(getContext()).dir(), n), ParcelFileDescriptor.MODE_CREATE
                | ParcelFileDescriptor.MODE_TRUNCATE | ParcelFileDescriptor.MODE_WRITE_ONLY);
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}

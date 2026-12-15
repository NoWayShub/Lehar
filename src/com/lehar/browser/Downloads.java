package com.lehar.browser;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.webkit.CookieManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** The download list: start, pause, resume, delete. */
final class Downloads {
    static final int RUNNING = 0, PAUSED = 1, FAILED = 2, DONE = 3;

    static final class Item {
        long id;
        String url, name, mime, ua, referer, validator, uri, error;
        volatile long done, total = -1;
        volatile int state;
        /** Bumped on every pause or resume so an old worker thread knows to quit. */
        volatile int run;
    }

    private static Downloads instance;
    final List<Item> items = new ArrayList<Item>();
    private final Context app;
    private final SharedPreferences p;

    static synchronized Downloads get(Context c) {
        if (instance == null) instance = new Downloads(c.getApplicationContext());
        return instance;
    }

    private Downloads(Context c) {
        app = c;
        p = c.getSharedPreferences("downloads", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item d = new Item();
                d.id = o.getLong("id");
                d.url = o.getString("url");
                d.name = o.getString("name");
                d.mime = o.optString("mime", null);
                d.ua = o.optString("ua", null);
                d.referer = o.optString("referer", null);
                d.validator = o.optString("validator", null);
                d.uri = o.optString("uri", null);
                d.done = o.optLong("done");
                d.total = o.optLong("total", -1);
                d.state = o.optInt("state", PAUSED);
                if (d.state == RUNNING) d.state = PAUSED;  // the app was closed mid-download
                items.add(d);
            }
        } catch (Exception ignored) { }
    }

    synchronized void save() {
        JSONArray a = new JSONArray();
        try {
            for (Item d : items)
                a.put(new JSONObject().put("id", d.id).put("url", d.url).put("name", d.name).putOpt("mime", d.mime)
                        .putOpt("ua", d.ua).putOpt("referer", d.referer).putOpt("validator", d.validator)
                        .putOpt("uri", d.uri).put("done", d.done).put("total", d.total).put("state", d.state));
        } catch (Exception ignored) { }
        p.edit().putString("list", a.toString()).apply();
    }

    synchronized List<Item> snapshot() { return new ArrayList<Item>(items); }

    synchronized boolean active() {
        for (Item d : items) if (d.state == RUNNING) return true;
        return false;
    }

    void add(String url, String name, String mime, String ua, String referer) {
        Item d = new Item();
        d.id = System.currentTimeMillis();
        d.url = url;
        d.name = name.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_");
        d.mime = mime;
        d.ua = ua;
        d.referer = referer;
        synchronized (this) { items.add(0, d); }
        resume(d);
    }

    private File part(Item d) {
        File dir = app.getExternalFilesDir(null);
        if (dir == null) dir = app.getFilesDir();
        return new File(dir, "part-" + d.id);
    }

    void pause(Item d) {
        d.run++;
        d.state = PAUSED;
        save();
    }

    void resume(final Item d) {
        final int mine = ++d.run;
        d.state = RUNNING;
        d.error = null;
        save();
        DownloadService.start(app);
        new Thread() {
            @Override public void run() { work(d, mine); }
        }.start();
    }

    private void work(final Item d, final int mine) {
        try {
            Fetch f = new Fetch();
            f.url = d.url;
            f.userAgent = d.ua;
            f.referer = d.referer;
            f.validator = d.validator;
            File part = part(d);
            boolean complete = f.run(part, new Fetch.Job() {
                long saved;
                public boolean stopped() { return d.run != mine; }
                public String cookie(String url) { return CookieManager.getInstance().getCookie(url); }
                public void progress(long done, long total) {
                    d.done = done;
                    d.total = total;
                    if (System.currentTimeMillis() - saved > 2000) {
                        saved = System.currentTimeMillis();
                        save();
                    }
                }
            });
            if (d.run != mine) return;
            d.validator = f.validator;
            if (complete) {
                publish(d, part);
                part.delete();
                d.state = DONE;
            }
        } catch (Exception e) {
            if (d.run != mine) return;
            d.state = FAILED;
            d.error = e.getMessage();
        }
        save();
    }

    /** Copy the finished file into the phone's Downloads folder. */
    private void publish(final Item d, File part) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put("_display_name", d.name);
            if (d.mime != null && d.mime.length() > 0) v.put("mime_type", d.mime);
            v.put("relative_path", "Download/");
            v.put("is_pending", 1);
            Uri uri = app.getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
            if (uri == null) throw new IOException("Couldn't save the file");
            try {
                copy(new FileInputStream(part), app.getContentResolver().openOutputStream(uri));
            } catch (IOException e) {
                app.getContentResolver().delete(uri, null, null);
                throw e;
            }
            ContentValues ready = new ContentValues();
            ready.put("is_pending", 0);
            app.getContentResolver().update(uri, ready, null, null);
            d.uri = uri.toString();
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            dir.mkdirs();
            File out = new File(dir, d.name);
            for (int i = 1; out.exists(); i++) out = new File(dir, i + "-" + d.name);
            copy(new FileInputStream(part), new FileOutputStream(out));
            MediaScannerConnection.scanFile(app, new String[]{out.getPath()}, null,
                    new MediaScannerConnection.OnScanCompletedListener() {
                        public void onScanCompleted(String path, Uri uri) {
                            if (uri != null) { d.uri = uri.toString(); save(); }
                        }
                    });
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        try {
            byte[] buf = new byte[65536];
            for (int n = in.read(buf); n >= 0; n = in.read(buf)) out.write(buf, 0, n);
        } finally {
            in.close();
            if (out != null) out.close();
        }
    }

    /** Remove from the list and delete the file. */
    void delete(Item d) {
        d.run++;
        synchronized (this) { items.remove(d); }
        part(d).delete();
        if (d.uri != null) {
            try {
                app.getContentResolver().delete(Uri.parse(d.uri), null, null);
            } catch (Exception ignored) { }
        }
        save();
    }

    Intent openIntent(Item d) {
        if (d.uri == null) return null;
        Uri u = Uri.parse(d.uri);
        String type = app.getContentResolver().getType(u);
        return new Intent(Intent.ACTION_VIEW).setDataAndType(u, type != null ? type : d.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}

package com.lehar.browser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;

/** Resumable HTTP download into a file. Plain Java, so it can be tested on the JVM. */
public final class Fetch {
    public interface Job {
        boolean stopped();
        String cookie(String url);
        void progress(long done, long total);
    }

    public String url, userAgent, referer, validator;

    /** Returns true when the whole file is on disk, false when stopped. */
    public boolean run(File part, Job job) throws IOException {
        long have = part.exists() ? part.length() : 0;
        String next = url;
        HttpURLConnection c = null;
        int code = 0;
        for (int hop = 0; hop < 8; hop++) {
            c = (HttpURLConnection) new URL(next).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept-Encoding", "identity");
            if (userAgent != null) c.setRequestProperty("User-Agent", userAgent);
            if (referer != null) c.setRequestProperty("Referer", referer);
            String cookie = job.cookie(next);
            if (cookie != null) c.setRequestProperty("Cookie", cookie);
            if (have > 0) {
                c.setRequestProperty("Range", "bytes=" + have + "-");
                if (validator != null) c.setRequestProperty("If-Range", validator);
            }
            code = c.getResponseCode();
            if (code < 300 || code >= 400) break;
            String to = c.getHeaderField("Location");
            c.disconnect();
            if (to == null) break;
            next = new URL(new URL(next), to).toString();
        }
        try {
            if (code == 416 && have > 0 && ("bytes */" + have).equals(c.getHeaderField("Content-Range"))) return true;
            if (code != 200 && code != 206) throw new IOException("Server error " + code);
            if (code == 206) {
                String range = c.getHeaderField("Content-Range");
                if (range == null || !range.startsWith("bytes " + have + "-")) throw new IOException("Bad resume reply");
            } else {
                have = 0;  // server ignored the range, or the file changed
            }
            String tag = c.getHeaderField("ETag");
            validator = tag != null && !tag.startsWith("W/") ? tag : c.getHeaderField("Last-Modified");
            long length = -1;
            try { length = Long.parseLong(c.getHeaderField("Content-Length")); } catch (Exception ignored) { }
            long total = length < 0 ? -1 : have + length;
            InputStream in = c.getInputStream();
            RandomAccessFile out = new RandomAccessFile(part, "rw");
            try {
                out.setLength(have);
                out.seek(have);
                byte[] buf = new byte[65536];
                job.progress(have, total);
                for (int n = in.read(buf); n >= 0; n = in.read(buf)) {
                    if (job.stopped()) return false;
                    out.write(buf, 0, n);
                    have += n;
                    job.progress(have, total);
                }
            } finally {
                out.close();
                in.close();
            }
            if (total >= 0 && have < total) throw new IOException("Connection lost");
            return !job.stopped();
        } finally {
            c.disconnect();
        }
    }
}

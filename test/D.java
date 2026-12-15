import com.lehar.browser.Fetch;
import com.lehar.browser.Url;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.*;

public class D {
    static void ok(boolean b, String what) { if (!b) throw new AssertionError(what); }
    public static void main(String[] a) throws Exception {
        final byte[] data = new byte[700000];
        new Random(1).nextBytes(data);
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/go", new HttpHandler() { public void handle(HttpExchange x) throws IOException {
            x.getResponseHeaders().add("Location", "/file"); x.sendResponseHeaders(302, -1); x.close(); } });
        s.createContext("/file", new HttpHandler() { public void handle(HttpExchange x) throws IOException {
            String r = x.getRequestHeaders().getFirst("Range");
            int from = r == null ? 0 : Integer.parseInt(r.substring(6, r.length() - 1));
            x.getResponseHeaders().add("ETag", "\"v1\"");
            if (from >= data.length) { x.getResponseHeaders().add("Content-Range", "bytes */" + data.length); x.sendResponseHeaders(416, -1); x.close(); return; }
            if (r != null) x.getResponseHeaders().add("Content-Range", "bytes " + from + "-" + (data.length - 1) + "/" + data.length);
            x.sendResponseHeaders(r == null ? 200 : 206, data.length - from);
            try { x.getResponseBody().write(data, from, data.length - from); } catch (IOException e) { }
            x.close(); } });
        s.start();
        File part = File.createTempFile("part", "bin"); part.delete();
        Fetch f = new Fetch();
        f.url = "http://127.0.0.1:" + s.getAddress().getPort() + "/go";
        final long[] seen = new long[1];
        final long[] limit = {200000};
        Fetch.Job job = new Fetch.Job() {
            public boolean stopped() { return seen[0] >= limit[0]; }
            public String cookie(String u) { return null; }
            public void progress(long d, long t) { seen[0] = d; }
        };
        ok(!f.run(part, job), "pause should return false");
        long half = part.length();
        ok(half > 0 && half < data.length, "partial file " + half);
        limit[0] = Long.MAX_VALUE;
        ok(f.run(part, job), "resume should finish");
        ok(Arrays.equals(Files.readAllBytes(part.toPath()), data), "bytes differ after resume");
        ok(f.run(part, job), "already complete (416)");
        System.out.println("download pause/resume/redirect OK (paused at " + half + ")");
        Set<String> hosts = new HashSet<String>(Files.readAllLines(new File("assets/hosts.txt").toPath()));
        for (String h : new String[]{"google.com", "www.youtube.com", "m.youtube.com", "open.spotify.com", "i.scdn.co",
                "rr3---sn-abc.googlevideo.com", "i.ytimg.com", "github.com", "en.wikipedia.org", "www.district.in"})
            ok(!Url.listed(hosts, h) && !Url.isAd(h), "wrongly blocked " + h);
        ok(Url.listed(hosts, "ad.doubleclick.net"), "doubleclick not blocked");
        ok(Url.isAdPath("m.youtube.com", "/api/stats/ads") && !Url.isAdPath("m.youtube.com", "/watch"), "path rule");
        System.out.println("block list OK (" + hosts.size() + " domains)");
        s.stop(0);
    }
}

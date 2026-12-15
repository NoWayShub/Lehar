import com.lehar.browser.Url;
public class T {
    static void eq(Object a, Object b) { if (!a.equals(b)) throw new AssertionError(a + " != " + b); }
    public static void main(String[] x) {
        String s = "S=";
        eq(Url.fromInput("google.com", s), "https://google.com");
        eq(Url.fromInput(" http://a.in/x ", s), "http://a.in/x");
        eq(Url.fromInput("192.168.1.1:8080", s), "https://192.168.1.1:8080");
        eq(Url.fromInput("hello world", s), "S=hello+world");
        eq(Url.fromInput("3.14", s), "S=3.14");
        eq(Url.fromInput("javascript:alert(1)", s), "S=javascript%3Aalert%281%29");
        eq(Url.host("https://www.wikipedia.org/a"), "wikipedia.org");
        eq(Url.isAd("ads.doubleclick.net"), true);
        eq(Url.isAd("notdoubleclick.net"), false);
        eq(Url.site("a.b.cutout.pro"), "cutout.pro");
        eq(Url.site("www.amazon.co.in"), "amazon.co.in");
        eq(Url.site("imgbb.com"), "imgbb.com");
        System.out.println("URL tests passed");
    }
}

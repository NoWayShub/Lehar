import com.lehar.browser.News;
import java.util.List;

public class N {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    public static void main(String[] a) {
        String xml = "<rss><channel><title>Feed</title>"
            + "<item>\n<title><![CDATA[India's 1st &amp; more]]></title><link><![CDATA[https://x.com/a]]></link>"
            + "<pubDate><![CDATA[Mon, 14 Dec 2026 15:24:37 +0530]]></pubDate>"
            + "<media:content url=\"https://img.com/a.jpg?im=x&amp;w=1\" type=\"image/jpeg\"><media:description>d</media:description></media:content></item>"
            + "<item><title>Two &#8217;q&#8217;</title><link>https://x.com/b</link><StoryImage>http://img.com/b.jpg</StoryImage></item>"
            + "<item><title></title><link>https://x.com/c</link></item>"
            + "<item><title>No picture</title><link>https://x.com/d</link></item></channel></rss>";
        List<News.Story> s = News.parse(xml, "NDTV", 10);
        check(s.size() == 3, "count " + s.size());
        check(s.get(0).title.equals("India's 1st & more"), s.get(0).title);
        check(s.get(0).image.equals("https://img.com/a.jpg?im=x&w=1"), s.get(0).image);
        check(s.get(0).at > 0, "date");
        check(s.get(1).title.equals("Two ’q’") && s.get(1).image.equals("https://img.com/b.jpg"), "story image");
        check(s.get(2).image == null && s.get(2).at == 0, "bare");
        check(News.parse("<html>blocked</html>", "x", 5).isEmpty(), "junk");
        check(News.ago(1000, 1000 + 3 * 3600000L).equals("3h ago"), "ago");
        System.out.println("news tests passed");
    }
}

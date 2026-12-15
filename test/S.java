import com.lehar.browser.Suggest;
import java.util.*;

public class S {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    public static void main(String[] a) {
        check(Suggest.parse("[\"you\",[\"youtube\",\"you \\\"x\\\"\",\"\\u0928\"],[\"\",\"\"],{\"k\":1}]")
                .equals(Arrays.asList("youtube", "you \"x\"", "\u0928")), "google format");
        check(Suggest.parse("[\"zz\",[]]").isEmpty(), "empty");
        check(Suggest.parse("<html>blocked</html>").isEmpty(), "junk");
        List<String[]> v = new ArrayList<String[]>();
        v.add(new String[]{"Some video", "https://m.youtube.com/watch?v=1"});
        v.add(new String[]{"Cutout", "https://www.cutout.pro/pricing"});
        v.add(new String[]{"How to youth", "https://example.com/youth"});
        List<String[]> r = Suggest.sites("you", v, 4);
        check(r.get(0)[1].equals("https://m.youtube.com/") && r.get(0)[0].equals("youtube.com"), "site first");
        check(r.get(1)[1].endsWith("watch?v=1") && r.get(2)[1].endsWith("/youth"), "pages");
        check(Suggest.sites("CUT", v, 4).get(0)[1].equals("https://www.cutout.pro/"), "case");
        check(Suggest.sites("", v, 4).isEmpty(), "blank");
        check(Suggest.sendable("weather delhi") && !Suggest.sendable("a@b.com") && !Suggest.sendable("x.com/p"), "privacy");
        System.out.println("suggestion tests passed");
    }
}

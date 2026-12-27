package app.glasshome.launcher;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

public class NasFolderTest {
    @Test
    public void readsNginxStyleListing() throws Exception {
        String html = "<a href=\"../\">../</a><a href=\"?C=N;O=D\">Name</a>"
                + "<a href=\"night/\">night/</a><a href=\"Lake%20View.JPG\">Lake View.JPG</a>"
                + "<a href=\"notes.txt\">notes.txt</a><a href=\"http://other.site/a.jpg\">x</a>"
                + "<a href=\"/other/b.png\">b</a><a href=\"pic.webp\">pic</a><a href=\"pic.webp\">again</a>";
        assertEquals(Arrays.asList(
                "http://nas.local/wallpapers/night/",
                "http://nas.local/wallpapers/Lake%20View.JPG",
                "http://nas.local/wallpapers/pic.webp"),
                NasFolder.links(html, "http://nas.local/wallpapers/"));
    }

    @Test
    public void readsAbsoluteLinksInsideTheFolder() throws Exception {
        String html = "<a href='rain/'>rain</a><A HREF=\"/wallpapers/day/\">day</A>";
        assertEquals(Arrays.asList("http://nas.local/wallpapers/rain/", "http://nas.local/wallpapers/day/"),
                NasFolder.links(html, "http://nas.local/wallpapers/"));
    }
}

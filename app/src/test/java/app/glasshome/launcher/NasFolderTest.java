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

    @Test
    public void browseCountsFoldersAndPhotos() throws Exception {
        String html = "<a href=\"../\">up</a><a href=\"2024/\">2024</a><a href=\"a.jpg\">a</a><a href=\"b.png\">b</a>";
        org.json.JSONObject f = NasFolder.browse(html, "http://nas.local/photos/");
        assertEquals("2024/", f.getJSONArray("dirs").getString(0));
        assertEquals(2, f.getInt("images"));
    }

    @Test
    public void cleanAcceptsOnlyPlainHttpAddresses() throws Exception {
        assertEquals("http://192.168.1.50/photos/", NasFolder.clean(" http://192.168.1.50/photos "));
        assertEquals("", NasFolder.clean("smb://nas/photos"));
        assertEquals("", NasFolder.clean("javascript:alert(1)"));
        assertEquals("", NasFolder.clean("http://nas/a?x=1"));
        assertEquals("http://nas.local/w/", NasFolder.folder("", new org.json.JSONObject().put("wallpapers", new org.json.JSONObject().put("nas", "http://nas.local/w"))));
    }
}

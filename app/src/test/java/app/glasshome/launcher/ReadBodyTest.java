package app.glasshome.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class ReadBodyTest {
    private static String read(String raw) throws Exception {
        return OverlayService.readBody(new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void readsMakerApiPost() throws Exception {
        String body = "{\"content\":{\"name\":\"pushed\",\"value\":\"1\"}}";
        assertEquals(body, read("POST / HTTP/1.1\r\nHost: tv\r\ncontent-length: " + body.length() + "\r\n\r\n" + body));
    }

    @Test
    public void refusesOtherRequests() throws Exception {
        assertNull(read("GET / HTTP/1.1\r\nHost: tv\r\n\r\n"));                       // not a POST
        assertNull(read("POST / HTTP/1.1\r\nHost: tv\r\n\r\n{}"));                    // no length
        assertNull(read("POST / HTTP/1.1\r\nContent-Length: 999999\r\n\r\n{}"));      // too big
        assertNull(read("POST / HTTP/1.1\r\nContent-Length: 10\r\n\r\n{}"));          // body cut short
        assertNull(read("POST / HTTP/1.1\r\nContent-Length: 2"));                     // headers never end
    }
}

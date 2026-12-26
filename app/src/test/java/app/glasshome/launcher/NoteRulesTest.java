package app.glasshome.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class NoteRulesTest {
    private static final String CONFIG = "{\"notifications\":{\"rules\":["
            + "{\"device\":12,\"attribute\":\"pushed\",\"title\":\"Someone's at the door\",\"icon\":\"bell\",\"urgent\":true,\"cam\":\"doorbell\"},"
            + "{\"device\":2,\"attribute\":\"contact\",\"value\":\"open\",\"title\":\"{name} opened\",\"icon\":\"door\"},"
            + "{\"attribute\":\"battery\",\"below\":20,\"title\":\"{name} battery low\",\"body\":\"{value}% left\",\"icon\":\"battery\",\"cooldown\":3600}"
            + "]}}";

    private static JSONObject ev(String dev, String name, String attr, String value) throws Exception {
        return new JSONObject().put("deviceId", dev).put("displayName", name).put("name", attr).put("value", value);
    }

    @Test
    public void matchesAndFillsTemplates() throws Exception {
        NoteRules r = new NoteRules(new JSONObject(CONFIG));
        JSONObject bell = r.match(ev("12", "Doorbell", "pushed", "1"), 0);
        assertTrue(bell.getBoolean("urgent"));
        assertEquals("doorbell", bell.getString("cam"));
        assertEquals("Front door opened", r.match(ev("2", "Front door", "contact", "open"), 0).getString("title"));
        JSONObject batt = r.match(ev("7", "Garage sensor", "battery", "15"), 0);
        assertEquals("Garage sensor battery low", batt.getString("title"));
        assertEquals("15% left", batt.getString("body"));
    }

    @Test
    public void ignoresNonMatches() throws Exception {
        NoteRules r = new NoteRules(new JSONObject(CONFIG));
        assertNull(r.match(ev("2", "Front door", "contact", "closed"), 0)); // wrong value
        assertNull(r.match(ev("3", "Back door", "contact", "open"), 0));    // wrong device
        assertNull(r.match(ev("7", "Sensor", "battery", "55"), 0));         // not below
        assertNull(r.match(ev("7", "Sensor", "battery", "n/a"), 0));        // not a number
        assertNull(r.match(ev("4", "Kitchen", "switch", "on"), 0));         // no rule
        assertNull(r.match(null, 0));
        assertTrue(new NoteRules(new JSONObject("{}")).isEmpty());
    }

    @Test
    public void cooldownSuppressesBursts() throws Exception {
        NoteRules r = new NoteRules(new JSONObject(CONFIG));
        JSONObject e = ev("12", "Doorbell", "pushed", "1");
        assertTrue(r.match(e, 0) != null);
        assertNull(r.match(e, 10_000));          // within the default 30 s
        assertTrue(r.match(e, 31_000) != null);  // after it
    }
}

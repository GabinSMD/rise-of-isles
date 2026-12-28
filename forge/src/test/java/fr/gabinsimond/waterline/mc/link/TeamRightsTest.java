package fr.gabinsimond.waterline.mc.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TeamRightsTest {

    private static final String MORVAN = "11111111-1111-4111-8111-111111111111";

    private static Map<UUID, String> read(String json) {
        return TeamRights.read(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void uneReponseSansEquipeNeRetireRienAPersonne() {
        assertNull(read("{\"ordres\":[]}"));
        assertNull(read("{\"equipe\":null}"));
        assertEquals(Map.of(), read("{\"equipe\":[]}"));
    }

    @Test
    void seulsLesRangsConnusComptent() {
        assertEquals(Map.of(UUID.fromString(MORVAN), "moderateur"), read("{\"equipe\":["
            + "{\"uuid\":\"" + MORVAN + "\",\"rang\":\"moderateur\"},"
            + "{\"uuid\":\"22222222-2222-4222-8222-222222222222\",\"rang\":\"operateur\"},"
            + "{\"uuid\":\"1-1-1-1-1\",\"rang\":\"admin\"}, 4, {}]}"));
    }
}

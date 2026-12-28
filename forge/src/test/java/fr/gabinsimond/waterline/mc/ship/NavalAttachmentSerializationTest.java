package fr.gabinsimond.waterline.mc.ship;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * L'attachment traverse la sauvegarde par Jackson. Ce test ne lance pas Minecraft : il vérifie
 * seulement que la forme sérialisée contient l'eau et rien d'autre.
 */
class NavalAttachmentSerializationTest {

    /** Comme Valkyrien Skies : les champs seulement. Un accesseur sans annotation y est ignoré. */
    private static ObjectMapper shipMapper() {
        return new ObjectMapper()
            .setVisibility(PropertyAccessor.ALL, Visibility.NONE)
            .setVisibility(PropertyAccessor.FIELD, Visibility.ANY);
    }

    @Test
    void roundTripsStoredWaterAndNothingElse() throws Exception {
        ObjectMapper mapper = shipMapper();

        NavalDamageAttachment before = new NavalDamageAttachment();
        before.setStoredWater(new double[] {-28665853, 124, 12290049, 2.5, 20, 4, 7, 1.0});

        String json = mapper.writeValueAsString(before);
        NavalDamageAttachment after = mapper.readValue(json, NavalDamageAttachment.class);

        assertArrayEquals(before.getStoredWater(), after.getStoredWater(), 1e-9);
        assertEquals(8, after.getStoredWater().length);
    }

    @Test
    void serialisedFormCarriesNoRuntimeState() throws Exception {
        String json = shipMapper().writeValueAsString(new NavalDamageAttachment());
        // grid, compartments, plan d'eau : tout cela se recalcule au chargement
        assertFalse(json.contains("model"));
        assertFalse(json.contains("seaPlane"));
        assertFalse(json.contains("waterSnapshot"));
        assertFalse(json.contains("gate"));
    }

    @Test
    void survivesAnAbsentOrEmptyWaterList() throws Exception {
        ObjectMapper mapper = shipMapper();
        NavalDamageAttachment loaded = mapper.readValue("{}", NavalDamageAttachment.class);
        assertEquals(0, loaded.getStoredWater().length, "un navire neuf démarre à sec");
    }
}

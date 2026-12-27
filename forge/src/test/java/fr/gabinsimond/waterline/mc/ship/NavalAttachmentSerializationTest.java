package fr.gabinsimond.waterline.mc.ship;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.gabinsimond.waterline.core.WaterLedger;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * L'attachment traverse la sauvegarde par Jackson. Ce test ne lance pas Minecraft : il vérifie
 * seulement que la forme sérialisée contient l'eau et rien d'autre.
 */
class NavalAttachmentSerializationTest {

    @Test
    void roundTripsStoredWaterAndNothingElse() throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        NavalDamageAttachment before = new NavalDamageAttachment();
        before.setStoredWater(List.of(
            new WaterLedger.Entry(12, 4, 7, 2.5),
            new WaterLedger.Entry(20, 4, 7, 1.0)));

        String json = mapper.writeValueAsString(before);
        NavalDamageAttachment after = mapper.readValue(json, NavalDamageAttachment.class);

        assertEquals(2, after.getStoredWater().size());
        assertEquals(12, after.getStoredWater().get(0).sumpX());
        assertEquals(2.5, after.getStoredWater().get(0).volume(), 1e-9);
    }

    @Test
    void serialisedFormCarriesNoRuntimeState() throws Exception {
        String json = new ObjectMapper().writeValueAsString(new NavalDamageAttachment());
        // grid, compartments, plan d'eau : tout cela se recalcule au chargement
        assertFalse(json.contains("model"));
        assertFalse(json.contains("seaPlane"));
        assertFalse(json.contains("waterSnapshot"));
        assertFalse(json.contains("gate"));
    }

    @Test
    void survivesAnAbsentOrEmptyWaterList() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        NavalDamageAttachment loaded = mapper.readValue("{}", NavalDamageAttachment.class);
        assertEquals(0, loaded.getStoredWater().size(), "un navire neuf démarre à sec");
    }
}

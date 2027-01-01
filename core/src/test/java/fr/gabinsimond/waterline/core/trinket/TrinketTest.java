package fr.gabinsimond.waterline.core.trinket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class TrinketTest {

    private static final Path RESOURCES = Path.of("../forge/src/main/resources");

    @Test
    void everyPlaceHasSomethingToWear() {
        var used = EnumSet.noneOf(Place.class);
        Stream.of(Trinket.values()).forEach(one -> used.add(one.place()));
        assertEquals(EnumSet.allOf(Place.class), used);
    }

    /** Un emplacement déplacé habillerait la jambe avec un chapeau dans les mondes déjà joués. */
    @Test
    void savedPlacesNeverMove() {
        assertEquals(List.of("HEAD", "FACE", "EAR", "NECK", "SHOULDER", "HAND", "BELT", "LEG"),
            Stream.of(Place.values()).map(Enum::name).limit(8).toList());
    }

    @Test
    void treasureHoldsOnlyWhatCannotBeCrafted() {
        Random dice = new Random(1);
        for (int i = 0; i < 200; i++) {
            assertTrue(Trinket.found(dice).rare());
        }
    }

    /** Sans recette ni prix, un accessoire serait introuvable ; avec les deux, sa rareté ne voudrait rien dire. */
    @Test
    void eachIsDrawnNamedAndObtainableOneWay() throws Exception {
        String names = Files.readString(RESOURCES.resolve("assets/waterline/lang/fr_fr.json"));
        for (Trinket one : Trinket.values()) {
            assertEquals(!one.rare(), Files.exists(RESOURCES.resolve("data/waterline/recipes/" + one.id() + ".json")),
                one.id());
            assertTrue(names.contains("\"item.waterline." + one.id() + "\": \"" + one.title() + "\""), one.id());
            for (String file : List.of("modeles/" + one.id() + ".json", "models/item/" + one.id() + ".json",
                    "textures/item/" + one.id() + ".png", "textures/entity/accessoire/" + one.id() + ".png")) {
                assertTrue(Files.exists(RESOURCES.resolve("assets/waterline/" + file)), file);
            }
        }
    }
}

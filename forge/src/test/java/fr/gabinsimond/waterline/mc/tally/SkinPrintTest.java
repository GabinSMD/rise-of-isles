package fr.gabinsimond.waterline.mc.tally;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SkinPrintTest {

    private static final String PRINT = "cd3792dfebdad4db119a4c46c5459ff9a032f1664909ac6bab6f471d896ae783";

    private static Optional<String> read(String textures) {
        GameProfile profile = new GameProfile(new UUID(4, 2), "Morvan");
        profile.getProperties().put("textures", new Property("textures", Base64.getEncoder().encodeToString(textures.getBytes())));
        return SkinPrint.of(profile);
    }

    @Test
    void readsThePrintMojangGives() {
        assertEquals(Optional.of(PRINT),
            read("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + PRINT + "\"}}}"));
    }

    @Test
    void goesWithoutWhenThereIsNone() {
        assertEquals(Optional.empty(), SkinPrint.of(new GameProfile(new UUID(4, 2), "Morvan")));
        assertEquals(Optional.empty(), read("{\"textures\":{}}"));
        assertEquals(Optional.empty(), read("pas du json"));
        assertEquals(Optional.empty(), read("{\"textures\":{\"SKIN\":{\"url\":\"https://pirate.test/texture/" + PRINT + "\"}}}"));
    }
}

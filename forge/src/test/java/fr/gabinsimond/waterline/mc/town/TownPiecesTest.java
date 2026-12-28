package fr.gabinsimond.waterline.mc.town;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Dweller;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.TownPiece;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Les structures dessinées par scripts/batir_ports.py et le plan des ports doivent s'accorder. */
class TownPiecesTest {

    @Test
    void everyPieceHasItsStructureAtTheRightSize() throws IOException {
        for (TownPiece piece : TownPiece.values()) {
            for (Harbour harbour : Harbour.values()) {
                String file = piece.file(harbour);
                try (InputStream in = getClass().getResourceAsStream(
                        "/data/waterline/structures/" + file + ".nbt")) {
                    assertNotNull(in, file);
                    CompoundTag root = NbtIo.readCompressed(in);
                    ListTag size = root.getList("size", Tag.TAG_INT);
                    assertEquals(piece.depth(), size.getInt(0), file);
                    assertEquals(piece.width(), size.getInt(2), file);
                    // Un bloc d'un autre mod disparaîtrait en silence.
                    for (Tag entry : root.getList("palette", Tag.TAG_COMPOUND)) {
                        String space = ((CompoundTag) entry).getString("Name").split(":")[0];
                        assertTrue(Set.of("minecraft", "waterline").contains(space), file + " : " + entry);
                    }
                    for (Tag raw : root.getList("blocks", Tag.TAG_COMPOUND)) {
                        String role = ((CompoundTag) raw).getCompound("nbt").getString("metadata");
                        assertTrue(role.isEmpty() || Dweller.byId(role).isPresent(), file + " : " + role);
                    }
                }
            }
        }
    }
}

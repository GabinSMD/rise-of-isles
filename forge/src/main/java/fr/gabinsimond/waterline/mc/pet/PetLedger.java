package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.pet.Species;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les familiers de chacun, leurs ordres, et quand on a volé ou été volé. */
public final class PetLedger extends SavedData {

    private static final String FILE = "waterline_familiers";

    /** Un familier adopté. */
    static final class Kept {
        String name;
        final int coat;
        /** Vrai tant que son aptitude sert. */
        boolean working = true;
        /** Vrai s'il doit rester sur l'épaule. */
        boolean perched;
        /** Il boude jusqu'à cette heure du monde. */
        long sulks;

        Kept(String name, int coat) {
            this.name = name;
            this.coat = Math.floorMod(coat, Species.COATS);
        }
    }

    /** Ce qui concerne un joueur. */
    static final class Keeper {
        final Map<Species, Kept> pets = new EnumMap<>(Species.class);
        /** Celui qui est dehors, ou rien. */
        Species out;
        /** Le dernier sorti : c'est lui que le sifflet rappelle. */
        Species last;
        /** En millisecondes ; zéro : jamais. */
        long robbed;
        long victim;
        long day;
        int digs;
    }

    private final Map<UUID, Keeper> keepers = new HashMap<>();

    static PetLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PetLedger::load, PetLedger::new, FILE);
    }

    /** À lire seulement : rien n'est retenu de qui n'a pas de familier. */
    Keeper peek(UUID player) {
        Keeper known = keepers.get(player);
        return known == null ? new Keeper() : known;
    }

    /** À changer, puis {@link #setDirty}. */
    Keeper keeper(UUID player) {
        return keepers.computeIfAbsent(player, any -> new Keeper());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        keepers.forEach((player, keeper) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("maitre", player);
            one.putString("sorti", keeper.out == null ? "" : keeper.out.id());
            one.putString("dernier", keeper.last == null ? "" : keeper.last.id());
            one.putLong("vol", keeper.robbed);
            one.putLong("vole", keeper.victim);
            one.putLong("jour", keeper.day);
            one.putInt("fouilles", keeper.digs);
            CompoundTag pets = new CompoundTag();
            keeper.pets.forEach((species, kept) -> {
                CompoundTag pet = new CompoundTag();
                pet.putString("nom", kept.name);
                pet.putInt("robe", kept.coat);
                pet.putBoolean("travaille", kept.working);
                pet.putBoolean("perche", kept.perched);
                pet.putLong("boude", kept.sulks);
                pets.put(species.id(), pet);
            });
            one.put("familiers", pets);
            all.add(one);
        });
        tag.put("maitres", all);
        return tag;
    }

    private static PetLedger load(CompoundTag tag) {
        PetLedger ledger = new PetLedger();
        for (Tag raw : tag.getList("maitres", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Keeper keeper = ledger.keeper(one.getUUID("maitre"));
            CompoundTag pets = one.getCompound("familiers");
            for (String id : pets.getAllKeys()) {
                Species.byId(id).ifPresent(species -> {
                    CompoundTag pet = pets.getCompound(id);
                    Kept kept = new Kept(pet.getString("nom"), pet.getInt("robe"));
                    kept.working = pet.getBoolean("travaille");
                    kept.perched = pet.getBoolean("perche");
                    kept.sulks = pet.getLong("boude");
                    keeper.pets.put(species, kept);
                });
            }
            keeper.out = Species.byId(one.getString("sorti")).filter(keeper.pets::containsKey).orElse(null);
            keeper.last = Species.byId(one.getString("dernier")).filter(keeper.pets::containsKey).orElse(null);
            keeper.robbed = one.getLong("vol");
            keeper.victim = one.getLong("vole");
            keeper.day = one.getLong("jour");
            keeper.digs = one.getInt("fouilles");
        }
        return ledger;
    }
}

package fr.gabinsimond.waterline.mc.market;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Les comptes des marchés : offres des joueurs, ce qu'on leur doit, encombrement des étals, caisse des équipages. */
final class MarketBook extends SavedData {

    /**
     * Un lot à vendre, ou une commande. La marchandise d'une vente et l'argent d'une commande sont déjà ici : l'affaire
     * se conclut même si l'autre dort.
     *
     * @param wanted vrai pour une commande
     * @param price  doublons pour le lot entier
     */
    record Offer(int id, String isle, UUID owner, boolean wanted, ItemStack goods, int price, long posted) {}

    /** Ce qu'un joueur retire dans n'importe quel marché. */
    static final class Dues {
        int doubloons;
        final List<ItemStack> goods = new ArrayList<>();

        boolean isEmpty() {
            return doubloons == 0 && goods.isEmpty();
        }
    }

    private record Glut(double glut, long tick) {}

    private static final String FILE = "waterline_marches";
    private static final long DAY = 24 * 60 * 60 * 1000L;

    private final List<Offer> offers = new ArrayList<>();
    private final Map<UUID, Dues> dues = new HashMap<>();
    private final Map<String, Glut> gluts = new HashMap<>();
    private final Map<String, Integer> coffers = new HashMap<>();
    /** Touché aujourd'hui par chaque équipage. */
    private final Map<Integer, Integer> earned = new HashMap<>();
    private long day;
    private int lastId;

    static MarketBook of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MarketBook::load, MarketBook::new, FILE);
    }

    // ------------------------------------------------------------------ offres

    List<Offer> offers(String isle, boolean wanted) {
        return offers.stream().filter(one -> one.isle.equals(isle) && one.wanted == wanted).toList();
    }

    long count(String isle, UUID owner) {
        return offers.stream().filter(one -> one.isle.equals(isle) && one.owner.equals(owner)).count();
    }

    void post(String isle, UUID owner, boolean wanted, ItemStack goods, int price) {
        offers.add(new Offer(++lastId, isle, owner, wanted, goods.copy(), price, System.currentTimeMillis()));
        setDirty();
    }

    /** Retire l'offre du tableau. Vide si un autre a été plus rapide. */
    Optional<Offer> take(int id) {
        Optional<Offer> found = offers.stream().filter(one -> one.id == id).findFirst();
        found.ifPresent(one -> {
            offers.remove(one);
            setDirty();
        });
        return found;
    }

    /** Ces offres n'auront pas lieu : chacun retrouvera sa marchandise ou son argent. */
    void refund(Predicate<Offer> which) {
        for (Offer one : List.copyOf(offers)) {
            if (which.test(one)) {
                offers.remove(one);
                owe(one.owner, one.wanted ? one.price : 0, one.wanted ? ItemStack.EMPTY : one.goods);
            }
        }
    }

    void expire(int days) {
        long before = System.currentTimeMillis() - days * DAY;
        refund(one -> one.posted < before);
    }

    // ------------------------------------------------------------------ dus

    void owe(UUID player, int doubloons, ItemStack goods) {
        Dues due = dues.computeIfAbsent(player, one -> new Dues());
        due.doubloons += doubloons;
        if (!goods.isEmpty()) {
            due.goods.add(goods.copy());
        }
        setDirty();
    }

    Dues dues(UUID player) {
        return dues.getOrDefault(player, new Dues());
    }

    Dues settle(UUID player) {
        Dues due = dues.remove(player);
        setDirty();
        return due == null ? new Dues() : due;
    }

    // ------------------------------------------------------------------ marchand

    double glut(String isle, String goods) {
        Glut one = gluts.get(isle + "." + goods);
        return one == null ? 0 : one.glut;
    }

    long since(String isle, String goods, long now) {
        Glut one = gluts.get(isle + "." + goods);
        return one == null ? 0 : now - one.tick;
    }

    void glut(String isle, String goods, double glut, long now) {
        gluts.put(isle + "." + goods, new Glut(glut, now));
        setDirty();
    }

    // ------------------------------------------------------------------ caisse de l'équipage

    /** Ce que cet équipage a déjà touché aujourd'hui. */
    int earned(int crew) {
        long today = System.currentTimeMillis() / DAY;
        if (today != day) {
            day = today;
            earned.clear();
            setDirty();
        }
        return earned.getOrDefault(crew, 0);
    }

    void tithe(String isle, int crew, int doubloons) {
        if (doubloons > 0) {
            earned.put(crew, earned(crew) + doubloons);
            coffers.merge(isle, doubloons, Integer::sum);
            setDirty();
        }
    }

    int coffer(String isle) {
        return coffers.getOrDefault(isle, 0);
    }

    int empty(String isle) {
        Integer held = coffers.remove(isle);
        setDirty();
        return held == null ? 0 : held;
    }

    // ------------------------------------------------------------------ garder

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag posted = new ListTag();
        for (Offer offer : offers) {
            CompoundTag one = new CompoundTag();
            one.putInt("id", offer.id);
            one.putString("ile", offer.isle);
            one.putUUID("joueur", offer.owner);
            one.putBoolean("commande", offer.wanted);
            one.put("objet", offer.goods.save(new CompoundTag()));
            one.putInt("prix", offer.price);
            one.putLong("date", offer.posted);
            posted.add(one);
        }
        tag.put("offres", posted);
        ListTag owed = new ListTag();
        dues.forEach((player, due) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("joueur", player);
            one.putInt("doublons", due.doubloons);
            ListTag goods = new ListTag();
            due.goods.forEach(stack -> goods.add(stack.save(new CompoundTag())));
            one.put("objets", goods);
            owed.add(one);
        });
        tag.put("dus", owed);
        CompoundTag crowded = new CompoundTag();
        gluts.forEach((key, glut) -> {
            CompoundTag one = new CompoundTag();
            one.putDouble("glut", glut.glut);
            one.putLong("tick", glut.tick);
            crowded.put(key, one);
        });
        tag.put("etals", crowded);
        CompoundTag held = new CompoundTag();
        coffers.forEach(held::putInt);
        tag.put("caisses", held);
        CompoundTag today = new CompoundTag();
        earned.forEach((crew, sum) -> today.putInt(String.valueOf(crew), sum));
        tag.put("touche", today);
        tag.putLong("jour", day);
        tag.putInt("dernier", lastId);
        return tag;
    }

    private static MarketBook load(CompoundTag tag) {
        MarketBook book = new MarketBook();
        for (Tag raw : tag.getList("offres", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            book.offers.add(new Offer(one.getInt("id"), one.getString("ile"), one.getUUID("joueur"),
                one.getBoolean("commande"), ItemStack.of(one.getCompound("objet")), one.getInt("prix"), one.getLong("date")));
        }
        for (Tag raw : tag.getList("dus", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Dues due = new Dues();
            due.doubloons = one.getInt("doublons");
            one.getList("objets", Tag.TAG_COMPOUND).forEach(stack -> due.goods.add(ItemStack.of((CompoundTag) stack)));
            book.dues.put(one.getUUID("joueur"), due);
        }
        CompoundTag crowded = tag.getCompound("etals");
        for (String key : crowded.getAllKeys()) {
            CompoundTag one = crowded.getCompound(key);
            book.gluts.put(key, new Glut(one.getDouble("glut"), one.getLong("tick")));
        }
        CompoundTag held = tag.getCompound("caisses");
        held.getAllKeys().forEach(key -> book.coffers.put(key, held.getInt(key)));
        CompoundTag today = tag.getCompound("touche");
        today.getAllKeys().forEach(key -> book.earned.put(Integer.parseInt(key), today.getInt(key)));
        book.day = tag.getLong("jour");
        book.lastId = tag.getInt("dernier");
        return book;
    }
}

package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Zone;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.Fair;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * La grande foire : un port paie une marchandise le double, le temps d'une foire. Chaque caisse vendue fait baisser le
 * prix pour tous, comme au comptoir : les premiers arrivés font la meilleure affaire, une grosse cale se paie de moins
 * en moins bien.
 */
final class GreatFair implements Affair {

    static final GreatFair CALL = new GreatFair();

    private static final int[] COLOURS = {0xE8B53A, 0xB3312C, 0xF0F0F0, 0x2D6FA3};

    private GreatFair() {}

    @Override
    public String title() {
        return "Grande foire";
    }

    @Override
    public String told(Call call) {
        return call.port.title() + " paie " + percent() + " le prix pour toute caisse " + call.goods.of()
            + ". Elle s'achète à " + call.goods.source().title() + ".";
    }

    /** « le double », ou le pour cent si le serveur en a décidé autrement. */
    private static String percent() {
        int factor = SeaSettings.FAIR_PRICE.get();
        return factor == 200 ? "deux fois" : factor == 300 ? "trois fois" : factor + " % de";
    }

    @Override
    public String clue(Call call) {
        return "Vendez-y vos caisses " + call.goods.of();
    }

    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        return "La foire de " + call.port.title() + " remballe ses étals. Les prix redeviennent ce qu'ils étaient.";
    }

    @Override
    public int minutes() {
        return SeaSettings.FAIR_MINUTES.get();
    }

    /** Une foire finit à l'heure, même s'il y a du monde au port. */
    @Override
    public boolean busy(ServerLevel level, Call call) {
        return false;
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        PortLedger ports = PortLedger.of(level.getServer());
        List<Harbour> open = Arrays.stream(Harbour.values())
            .filter(port -> ports.where(port).filter(at -> at.dimension() == Level.OVERWORLD).isPresent()).toList();
        if (open.size() < Harbour.values().length) {
            return Optional.empty(); // la marchandise vient toujours de l'autre port
        }
        Harbour port = open.get(dice.nextInt(open.size()));
        List<Commodity> bought = Arrays.stream(Commodity.values()).filter(one -> one.source() != port).toList();
        BlockPos at = ports.where(port).orElseThrow().pos();
        Call call = new Call(SeaEvent.FOIRE, port.title(), level.getGameTime(), new Spot(at.getX(), at.getZ()),
            new Zone(at.getX(), at.getZ(), 0));
        call.found = true;
        call.port = port;
        call.goods = bought.get(dice.nextInt(bought.size()));
        return Optional.of(call);
    }

    /** Rien à bâtir : le port est là. */
    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        return true;
    }

    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        if (level.getGameTime() % 160 == 0) {
            firework(level, call.spot);
        }
        return false;
    }

    /** Un feu d'artifice au-dessus du port : on sait de loin que c'est la fête. */
    private static void firework(ServerLevel level, Spot spot) {
        Random dice = new Random(level.getRandom().nextLong());
        BlockPos at = new BlockPos(spot.x() + dice.nextInt(41) - 20, 0, spot.z() + dice.nextInt(41) - 20);
        if (!level.isLoaded(at)) {
            return;
        }
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag star = new CompoundTag();
        star.putByte("Type", (byte) (dice.nextInt(3) == 0 ? FireworkRocketItem.Shape.STAR : FireworkRocketItem.Shape.LARGE_BALL).getId());
        star.putIntArray("Colors", List.of(COLOURS[dice.nextInt(COLOURS.length)], COLOURS[0]));
        star.putBoolean("Trail", dice.nextBoolean());
        ListTag stars = new ListTag();
        stars.add(star);
        CompoundTag fireworks = rocket.getOrCreateTagElement("Fireworks");
        fireworks.putByte("Flight", (byte) 2);
        fireworks.put("Explosions", stars);
        int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
        level.addFreshEntity(new FireworkRocketEntity(level, at.getX() + 0.5, roof + 1, at.getZ() + 0.5, rocket));
    }

    static Optional<Fair> fair(Call call) {
        return call == null || call.kind != SeaEvent.FOIRE ? Optional.empty()
            : Optional.of(new Fair(call.port, call.goods, SeaSettings.FAIR_PRICE.get() / 100.0));
    }
}

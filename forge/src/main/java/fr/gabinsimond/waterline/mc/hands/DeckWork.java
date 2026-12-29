package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.DeckWalk.Cell;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.mc.NavalTicker;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.block.YardBlock;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.gunnery.PumpBlock;
import fr.gabinsimond.waterline.mc.sea.Sailor;
import fr.gabinsimond.waterline.mc.sea.Storm;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/** Le travail sur le pont : la toile du gabier, les planches et la pompe du charpentier, le sabre du sabreur. */
final class DeckWork {

    enum Sails { TOUTES, DEMI, AUCUNE }

    /** D'aussi loin, on tend une planche ou un cordage, faute de pouvoir approcher. */
    private static final double ARM = 12;
    /** Un coup de pompe toutes les cinq ticks : la moitié de ce que fait un joueur. */
    private static final double STROKE = 0.15;
    private static final int GRUDGE = 200;
    private static final double BLADE = 2.8;

    private final ShipHands crew;
    /** L'ordre en cours. Nul une fois exécuté : ensuite, le capitaine fait ce qu'il veut de ses voiles. */
    private Sails wanted;
    /** Ce qu'on portait avant la tempête. */
    private Sails before;
    private ShipDeck prize;
    private long left;

    DeckWork(ShipHands crew) {
        this.crew = crew;
    }

    // ------------------------------------------------------------------ gabier

    void trim(Sails order) {
        wanted = order;
        before = null;
    }

    void rig(Shipmate one) {
        storm(one);
        BlockPos yard = wanted == null ? null : wrong();
        if (yard != null) {
            boolean hoist = !YardBlock.hoisted(crew.level, yard);
            one.doing = hoist ? "hisse la toile" : "affale la toile";
            if (under(one, yard) && crew.done(one, yard, 30)) {
                YardBlock.trim(crew.level, yard, hoist);
            }
            return;
        }
        wanted = null;
        if (patch(one)) {
            return;
        }
        crew.idle(one, crew.deck.yards.isEmpty() ? crew.deck.middle() : deckBelow(crew.deck.yards.get(0)), "veille au gréement");
    }

    private void storm(Shipmate one) {
        if (Storm.brewing() && before == null && crew.deck.yards.stream().anyMatch(yard -> YardBlock.hoisted(crew.level, yard))) {
            crew.say(one, "La tempête vient. J'affale tout !");
            trim(Sails.AUCUNE);
            before = Sails.TOUTES;
        } else if (!Storm.brewing() && before != null) {
            crew.say(one, "Le ciel se dégage. Je renvoie la toile.");
            trim(before);
        }
    }

    /** La première vergue qui n'est pas comme on l'a demandé. */
    private BlockPos wrong() {
        for (int i = 0; i < crew.deck.yards.size(); i++) {
            BlockPos yard = crew.deck.yards.get(i);
            if (!crew.level.getBlockState(yard).is(WaterlineBlocks.YARD.get())) {
                continue; // abattue depuis
            }
            boolean up = wanted == Sails.TOUTES || wanted == Sails.DEMI && i % 2 == 0;
            if (YardBlock.hoisted(crew.level, yard) != up) {
                return yard;
            }
        }
        return null;
    }

    private BlockPos deckBelow(BlockPos high) {
        return new BlockPos(high.getX(), crew.deck.middle().getY(), high.getZ());
    }

    /** Au pied de la mâture, sans y grimper. */
    private boolean under(Shipmate one, BlockPos high) {
        boolean there = one.near(crew.deck, ShipDeck.cell(deckBelow(high)), ARM);
        if (there) {
            one.face(high);
        }
        return there;
    }

    /** Recoud une toile, ou en remet une arrachée. Faux s'il n'y a rien à faire. */
    private boolean patch(Shipmate one) {
        BlockPos torn = crew.deck.torn.stream().filter(pos -> torn(crew.level.getBlockState(pos))).findFirst().orElse(null);
        BlockPos gone = torn != null ? null : crew.deck.wounds().entrySet().stream()
            .filter(hole -> hole.getValue().is(WaterlineBlocks.SAIL.get())
                && crew.level.getBlockState(hole.getKey()).canBeReplaced()
                && hangs(hole.getKey())).map(Map.Entry::getKey).findFirst().orElse(null);
        BlockPos at = torn != null ? torn : gone;
        if (at == null) {
            return false;
        }
        if (crew.deck.count(stack -> stack.is(ItemTags.WOOL)) == 0) {
            crew.lack(one, "Une voile est déchirée, et il n'y a plus de laine dans les coffres.");
            return false;
        }
        one.doing = "recoud une voile";
        if (under(one, at) && crew.done(one, at, HandsSettings.MEND.get()) && crew.deck.take(stack -> stack.is(ItemTags.WOOL))) {
            BlockState sail = torn != null ? crew.level.getBlockState(at) : crew.deck.wounds().get(at);
            // Les voisines sont hissées ou non : la pièce neuve fait comme elles.
            BlockState above = crew.level.getBlockState(at.above());
            boolean up = above.is(WaterlineBlocks.SAIL.get()) ? above.getValue(SailBlock.HOISTED) : sail.getValue(SailBlock.HOISTED);
            put(at, sail.setValue(SailBlock.HOISTED, up)
                .setValue(SailBlock.INTEGRITY, torn != null ? sail.getValue(SailBlock.INTEGRITY) + 1 : 4));
            crew.level.playSound(null, at, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1, 1);
        }
        return true;
    }

    private static boolean torn(BlockState state) {
        return state.is(WaterlineBlocks.SAIL.get()) && state.getValue(SailBlock.INTEGRITY) < 4;
    }

    /** Une toile ne tient que sous une vergue ou sous une autre toile. */
    private boolean hangs(BlockPos pos) {
        BlockState above = crew.level.getBlockState(pos.above());
        return above.is(WaterlineBlocks.SAIL.get()) || above.is(WaterlineBlocks.YARD.get());
    }

    private void put(BlockPos at, BlockState state) {
        crew.level.setBlock(at, state, Block.UPDATE_ALL);
        HandsLedger.of(crew.level.getServer()).heal(crew.ship.getId(), at);
        NavalTicker.markDirty(crew.level, at);
        crew.redraw();
    }

    // ------------------------------------------------------------------ charpentier

    void mend(Shipmate one) {
        BlockPos hole = breach();
        if (hole != null && crew.deck.count(stack -> stack.is(ItemTags.PLANKS)) == 0) {
            crew.lack(one, "La coque est percée, et il n'y a plus de planches dans les coffres.");
            hole = null;
        }
        if (hole != null) {
            one.doing = "répare la coque";
            if (within(one, hole) && crew.done(one, hole, HandsSettings.MEND.get())
                    && crew.deck.take(stack -> stack.is(ItemTags.PLANKS))) {
                put(hole, crew.deck.wounds().get(hole));
                crew.level.playSound(null, hole, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, 0.8f);
            }
            return;
        }
        if (!pump(one)) {
            crew.idle(one, crew.deck.middle(), "veille à la coque");
        }
    }

    /** Près du trou s'il peut, sinon d'aussi près que le bras porte. */
    private boolean within(Shipmate one, BlockPos hole) {
        boolean there = one.near(crew.deck, ShipDeck.cell(hole), ARM);
        if (there) {
            one.face(hole);
        }
        return there;
    }

    /** Le trou le plus bas d'abord : c'est par là que l'eau entre. Ceux que d'autres ont bouchés s'oublient. */
    private BlockPos breach() {
        HandsLedger ledger = HandsLedger.of(crew.level.getServer());
        Map<BlockPos, BlockState> wounds = crew.deck.wounds();
        for (BlockPos closed : wounds.keySet().stream()
                .filter(pos -> !crew.level.getBlockState(pos).canBeReplaced()).toList()) {
            ledger.heal(crew.ship.getId(), closed);
        }
        return crew.deck.wounds().entrySet().stream().filter(hole -> !hole.getValue().is(WaterlineBlocks.SAIL.get()))
            .map(Map.Entry::getKey).min(Comparator.comparingInt((BlockPos pos) -> pos.getY()).thenComparing(pos -> pos)).orElse(null);
    }

    private boolean pump(Shipmate one) {
        NavalDamageAttachment hull = crew.ship.getAttachment(NavalDamageAttachment.class);
        if (hull == null) {
            return false;
        }
        for (BlockPos pump : crew.deck.pumps) {
            double water = hull.pump(pump.getX(), pump.getY(), pump.getZ(), PumpBlock.HOSE, 0);
            if (!Double.isNaN(water) && water > 0.05) {
                one.doing = "pompe la cale";
                if (one.near(crew.deck, ShipDeck.cell(pump), 2.5)) {
                    one.face(pump);
                    hull.pump(pump.getX(), pump.getY(), pump.getZ(), PumpBlock.HOSE, STROKE);
                    if (crew.now() % 20 < 5) {
                        one.swing(InteractionHand.MAIN_HAND);
                        crew.level.playSound(null, pump, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.4f, 0.7f);
                    }
                }
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ se battre

    /** Chacun rend les coups qu'on vient lui porter ; seul le sabreur va les chercher. */
    boolean fight(Shipmate one) {
        boolean swordsman = one.hand().duty == Duty.SABREUR;
        LivingEntity foe = nearestFoe(one, swordsman ? 14 : BLADE);
        if (foe == null) {
            return false;
        }
        if (one.distanceTo(foe) <= BLADE) {
            if (crew.now() >= one.busy || one.task != foe) {
                one.busy = crew.now() + (swordsman ? 15 : 25);
                one.strike(foe, swordsman ? 5 : 2);
            }
            one.task = foe;
            return true;
        }
        return swordsman && (one.near(one.deck(), cell(one.deck(), foe), 2) || one.isMarching());
    }

    private LivingEntity nearestFoe(Shipmate one, double reach) {
        return crew.level.getEntitiesOfClass(LivingEntity.class, one.getBoundingBox().inflate(reach), any -> hostile(one, any))
            .stream().min(Comparator.comparingDouble(one::distanceToSqr)).orElse(null);
    }

    private boolean hostile(Shipmate one, LivingEntity any) {
        ServerPlayer captain = crew.master;
        if (!any.isAlive() || any == captain || any instanceof Shipmate mate && mate.captain().equals(crew.captain)) {
            return false;
        }
        boolean grudge = captain.getLastHurtByMob() == any && captain.tickCount - captain.getLastHurtByMobTimestamp() < GRUDGE
            || captain.getLastHurtMob() == any && captain.tickCount - captain.getLastHurtMobTimestamp() < GRUDGE
            || one.getLastHurtByMob() == any && one.tickCount - one.getLastHurtByMobTimestamp() < GRUDGE;
        if (any instanceof ServerPlayer player) {
            return grudge && !player.isCreative() && !player.isSpectator() && !one.ours(player) && !Hands.sheltered(one.deck());
        }
        // Une bête de la cale ou un matelot de commerce ne risque rien, sauf si on l'a frappé.
        return any instanceof Sailor sailor ? sailor.pirate() || grudge
            : any instanceof Enemy || grudge && any instanceof Shipmate;
    }

    static Cell cell(ShipDeck deck, LivingEntity one) {
        Vector3d at = deck.ship.getTransform().getWorldToShip()
            .transformPosition(new Vector3d(one.getX(), one.getY() + 0.3, one.getZ()));
        return new Cell((int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z));
    }

    /** Il suit son capitaine à l'abordage, et rentre avec lui. */
    void guard(Shipmate one) {
        LoadedServerShip under = crew.master.isAlive() ? Voyages.under(crew.master).orElse(null) : null;
        boolean away = one.deck().ship.getId() != crew.ship.getId();
        if (under != null && under.getId() != crew.ship.getId() && enemy(under)) {
            left = 0;
            if (prize == null || prize.ship.getId() != under.getId() || crew.now() - prize.drawn > 100) {
                prize = ShipDeck.survey(crew.level, under);
            }
            if (prize == null) {
                return;
            }
            one.doing = "à l'abordage";
            Cell beside = prize.footing(ShipDeck.block(cell(prize, crew.master)), crew.taken(one));
            if (one.deck().ship.getId() != under.getId()) {
                if (beside != null) {
                    one.stand(prize, beside);
                }
            } else if (beside != null) {
                one.near(prize, beside, 3);
            }
            return;
        }
        if (away) {
            // Un saut, une chute à l'eau : on ne l'abandonne pas au premier pas.
            left = left == 0 ? crew.now() : left;
            Cell home = crew.deck.footing(crew.deck.middle(), crew.taken(one));
            if (home != null && (under != null || crew.now() - left > 60)) {
                one.stand(crew.deck, home);
                left = 0;
            }
            return;
        }
        if (under != null && under.getId() == crew.ship.getId() && crew.master.getVehicle() == null) {
            crew.idle(one, ShipDeck.block(cell(crew.deck, crew.master)), "vous garde");
        } else {
            crew.idle(one, crew.deck.middle(), "monte la garde");
        }
    }

    private boolean enemy(LoadedServerShip other) {
        CrewLedger ledger = CrewLedger.of(crew.level.getServer());
        UUID owner = ledger.masterOf(other.getId()).orElse(null);
        return owner == null || !owner.equals(crew.captain) && !ledger.roster().together(owner, crew.captain);
    }
}

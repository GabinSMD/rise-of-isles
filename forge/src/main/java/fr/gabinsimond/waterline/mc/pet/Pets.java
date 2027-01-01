package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.pet.Larceny;
import fr.gabinsimond.waterline.core.pet.Larceny.Verdict;
import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.IsleGuard;
import fr.gabinsimond.waterline.mc.net.CryView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.pet.PetLedger.Keeper;
import fr.gabinsimond.waterline.mc.pet.PetLedger.Kept;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.sea.Beast;
import fr.gabinsimond.waterline.mc.sea.Sailor;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** La vie des familiers : les croiser, les adopter, les appeler, et ce que chacun fait pour son maître. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Pets {

    private static final ResourceLocation FINDS = new ResourceLocation(Waterline.MOD_ID, "gameplay/fouille_de_l_ermite");
    /** Une marque posée sur qui s'est déjà fait voler. */
    private static final String ROBBED = "waterline_vole";

    private static final int WILD_EVERY = 10 * 20;
    /** Une jungle a plus de troncs et de mares que de bonnes places. */
    private static final int WILD_TRIES = 3;
    private static final double WILD_AROUND = 80;
    /** À côté d'un autre joueur, un objet qui vient de tomber est d'abord à lui. */
    private static final double THEIRS = 6;
    private static final int THEIRS_FOR = 200;
    /** Plus près, son maître le ramasse lui-même. */
    private static final double HAND = 2.5;
    /** Entre deux fouilles, il faut avoir changé de plage. */
    private static final double FRESH = 12;
    private static final long CRY_AGAIN = 90 * 20;
    private static final long SAIL_AGAIN = 300 * 20;
    private static final int CRY_EVERY = 60;

    /** Ce qui s'oublie quand le serveur s'arrête. */
    private static final class Watch {
        Pet pet;
        long mobRobbed = -100_000;
        long dug = -100_000;
        Vec3 dugAt;
        long cried = -1000;
        final Map<Object, Long> seen = new HashMap<>();
    }

    private static final Map<UUID, Watch> WATCHES = new HashMap<>();

    private Pets() {}

    // ------------------------------------------------------------------ lire

    static Kept kept(ServerPlayer master, Species species) {
        return PetLedger.of(master.server).peek(master.getUUID()).pets.get(species);
    }

    static boolean sulking(ServerPlayer master, Kept kept) {
        return kept.sulks > master.server.overworld().getGameTime();
    }

    /** Celui qui est dehors, ou {@code null}. */
    static Pet out(ServerPlayer master) {
        Watch watch = WATCHES.get(master.getUUID());
        return watch == null || watch.pet == null || watch.pet.isRemoved() ? null : watch.pet;
    }

    private static void tell(ServerPlayer player, String words, ChatFormatting colour) {
        player.displayClientMessage(Component.literal(words).withStyle(colour), true);
    }

    // ------------------------------------------------------------------ adopter, appeler, renvoyer

    /** La bête sauvage est conquise. Faux si ce joueur en a déjà une de son espèce. */
    static boolean tame(ServerPlayer player, Pet wild) {
        Kept kept = new Kept(wild.species().name(player.getRandom().nextInt(100)), wild.coat());
        if (!enrol(player, wild.species(), kept)) {
            return false;
        }
        send(player, null);
        wild.serve(player, kept);
        Watch watch = WATCHES.computeIfAbsent(player.getUUID(), any -> new Watch());
        watch.pet = wild;
        out(player, wild.species());
        player.sendSystemMessage(Component.literal(kept.name + ", " + wild.species().title() + ", vous suit désormais. ")
            .withStyle(ChatFormatting.GOLD).append(Component.literal(wild.species().skill()).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    /** Un familier sorti de sa cage. Faux si ce joueur en a déjà un de cette espèce. */
    static boolean adopt(ServerPlayer player, Species species, Kept kept) {
        if (!enrol(player, species, kept)) {
            return false;
        }
        send(player, species);
        player.sendSystemMessage(Component.literal(kept.name + ", " + species.title() + ", vous adopte. ")
            .withStyle(ChatFormatting.GOLD).append(Component.literal(species.skill()).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    private static boolean enrol(ServerPlayer player, Species species, Kept kept) {
        PetLedger ledger = PetLedger.of(player.server);
        Keeper keeper = ledger.keeper(player.getUUID());
        if (keeper.pets.containsKey(species)) {
            tell(player, "Vous avez déjà un " + species.title() + " : il serait jaloux.", ChatFormatting.RED);
            return false;
        }
        boolean first = keeper.pets.isEmpty();
        keeper.pets.put(species, kept);
        ledger.setDirty();
        if (first && !player.getInventory().contains(new ItemStack(PetRegistry.WHISTLE.get()))) {
            give(player, new ItemStack(PetRegistry.WHISTLE.get()));
        }
        Waterline.LOGGER.info("familiers : {} adopte {}, {}", player.getScoreboardName(), kept.name, species.id());
        return true;
    }

    /** Fait sortir celui-là et rentrer l'autre ; {@code null} pour n'en garder aucun dehors. */
    static void send(ServerPlayer player, Species species) {
        Pet before = out(player);
        if (before != null) {
            before.leave(player);
        }
        out(player, species);
    }

    private static void out(ServerPlayer player, Species species) {
        PetLedger ledger = PetLedger.of(player.server);
        Keeper keeper = ledger.keeper(player.getUUID());
        keeper.out = species;
        keeper.last = species == null ? keeper.last : species;
        ledger.setDirty();
    }

    /** Il entre en cage, et la cage vide devient la sienne. */
    static void cage(ServerPlayer player, Pet pet) {
        PetLedger ledger = PetLedger.of(player.server);
        Keeper keeper = ledger.keeper(player.getUUID());
        Kept kept = keeper.pets.get(pet.species());
        int slot = player.getInventory().findSlotMatchingItem(new ItemStack(PetRegistry.EMPTY_CAGE.get()));
        if (kept == null || slot < 0) {
            return;
        }
        player.getInventory().removeItem(slot, 1);
        send(player, null);
        keeper.pets.remove(pet.species());
        keeper.last = keeper.pets.keySet().stream().findFirst().orElse(null);
        ledger.setDirty();
        give(player, CageItem.of(pet.species(), kept));
        Waterline.LOGGER.info("familiers : {} met {} en cage", player.getScoreboardName(), kept.name);
    }

    private static void give(ServerPlayer player, ItemStack what) {
        if (!player.getInventory().add(what)) {
            player.drop(what, false);
        }
    }

    /** Un coup de sifflet. */
    static void whistle(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.9f);
        Keeper keeper = PetLedger.of(player.server).peek(player.getUUID());
        Pet pet = out(player);
        LivingEntity aimed = pet != null && pet.species() == Species.SINGE ? aimed(player) : null;
        if (aimed != null) {
            send(player, pet, aimed);
        } else if (pet != null) {
            PetTalk.open(player, pet);
        } else if (keeper.pets.isEmpty()) {
            tell(player, "Aucune bête ne répond. Apprivoisez-en une avec sa friandise.", ChatFormatting.GRAY);
        } else {
            Species species = keeper.last != null ? keeper.last : keeper.pets.keySet().iterator().next();
            send(player, species);
            tell(player, keeper.pets.get(species).name + " accourt.", ChatFormatting.GREEN);
        }
    }

    private static LivingEntity aimed(ServerPlayer player) {
        double reach = PetSettings.THROW.get();
        Vec3 eye = player.getEyePosition();
        Vec3 way = player.getLookAngle().scale(reach);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, eye.add(way),
            player.getBoundingBox().expandTowards(way).inflate(1), one -> one instanceof LivingEntity && !(one instanceof Pet)
                && one.isAlive() && one.isPickable() && !one.isSpectator() && player.hasLineOfSight(one), 0.3f);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    // ------------------------------------------------------------------ chaque seconde

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        int beat = player.tickCount + player.getId();
        if (beat % WILD_EVERY == WILD_EVERY / 4 && !player.isSpectator()) {
            passing(player);
        }
        if (beat % 10 != 0 || !player.isAlive() || player.isSpectator()) {
            return;
        }
        Species species = PetLedger.of(player.server).peek(player.getUUID()).out;
        if (species == null) {
            return;
        }
        Watch watch = WATCHES.computeIfAbsent(player.getUUID(), any -> new Watch());
        Pet pet = out(player);
        if (pet == null) {
            watch.pet = Pet.call(player, species, kept(player, species));
            return;
        }
        Kept kept = kept(player, species);
        if (!kept.working || sulking(player, kept) || !pet.idle()) {
            return;
        }
        switch (species) {
            case SINGE -> gather(player, pet);
            case PERROQUET -> watch(player, pet, watch);
            case ERMITE -> dig(player, pet, watch);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Watch watch = WATCHES.remove(event.getEntity().getUUID());
        if (watch != null && watch.pet != null && !watch.pet.isRemoved()) {
            watch.pet.leave((ServerPlayer) event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WATCHES.clear();
    }

    // ------------------------------------------------------------------ le singe ramasse

    private static void gather(ServerPlayer master, Pet pet) {
        if (master.isCrouching() || master.isInWater() || master.isFallFlying() || master.containerMenu != master.inventoryMenu) {
            return;
        }
        double reach = pet.aboard() ? Math.min(8, PetSettings.REACH.get()) : PetSettings.REACH.get();
        List<ItemEntity> around = master.level().getEntitiesOfClass(ItemEntity.class,
            master.getBoundingBox().inflate(reach, 4, reach), one -> wanted(master, one));
        around.sort(Comparator.comparingDouble(master::distanceToSqr));
        for (int i = 0; i < Math.min(3, around.size()); i++) { // chercher un chemin coûte : trois essais suffisent
            if (pet.fetch(around.get(i))) {
                return;
            }
        }
    }

    /** Ce qu'un joueur a posé exprès reste là, et ce qui tombe aux pieds d'un autre est à lui d'abord. */
    private static boolean wanted(ServerPlayer master, ItemEntity one) {
        return one.isAlive() && !one.hasPickUpDelay() && one.getOwner() == null && one.distanceTo(master) > HAND
            && !one.isInWater() && room(master, one.getItem())
            && (one.getAge() > THEIRS_FOR || master.level().getEntitiesOfClass(Player.class,
                one.getBoundingBox().inflate(THEIRS), other -> other != master && !other.isSpectator()
                    && !mates(master, other)).isEmpty());
    }

    private static boolean room(ServerPlayer master, ItemStack what) {
        Inventory bag = master.getInventory();
        return bag.getFreeSlot() >= 0 || bag.getSlotWithRemainingSpace(what) >= 0;
    }

    private static boolean mates(ServerPlayer master, Player other) {
        return CrewLedger.of(master.server).roster().together(master.getUUID(), other.getUUID());
    }

    static void pick(ServerPlayer master, Pet pet, ItemEntity one) {
        if (one.isAlive() && wanted(master, one) && ForgeEventFactory.onItemPickup(one, master) >= 0 && one.isAlive()) {
            ItemStack what = one.getItem().copy();
            pet.take(what, false);
            one.discard();
        }
    }

    static void receive(ServerPlayer master, Pet pet, ItemStack what) {
        String said = what.getCount() + " × " + what.getHoverName().getString();
        give(master, what.copy());
        pet.chatter(1.5f);
        tell(master, pet.getName().getString() + " vous rapporte " + said + ".", ChatFormatting.GREEN);
    }

    // ------------------------------------------------------------------ le singe chaparde

    private static void send(ServerPlayer master, Pet pet, LivingEntity victim) {
        Verdict verdict = judge(master, pet, victim);
        if (verdict != Verdict.OUI) {
            tell(master, verdict.words(), ChatFormatting.RED);
            return;
        }
        if (victim instanceof Mob mob && !pickpocket(mob)) {
            tell(master, mob.getPersistentData().getBoolean(ROBBED) ? "Ses poches sont déjà vides."
                : "Votre singe n'y trouverait rien.", ChatFormatting.GRAY);
            return;
        }
        pet.rob(victim);
        tell(master, pet.getName().getString() + " file vers " + victim.getName().getString() + ".", ChatFormatting.GOLD);
    }

    /** Monstres et marins, chacun une fois. Ni les habitants, ni les bêtes, ni les monstres géants. */
    private static boolean pickpocket(Mob mob) {
        return (mob instanceof Enemy || mob instanceof Sailor) && !(mob instanceof Beast) && mob.getBbHeight() < 3
            && !mob.getPersistentData().getBoolean(ROBBED);
    }

    private static Verdict judge(ServerPlayer master, Pet pet, LivingEntity victim) {
        if (sulking(master, kept(master, pet.species()))) {
            return Verdict.REPOS;
        }
        if (!pet.idle()) {
            return Verdict.CHARGE;
        }
        if (victim.distanceTo(master) > PetSettings.THROW.get() + 1) {
            return Verdict.TROP_LOIN;
        }
        Watch watch = WATCHES.get(master.getUUID());
        if (!(victim instanceof ServerPlayer robbed)) {
            return victim instanceof Mob && master.level().getGameTime() - watch.mobRobbed < PetSettings.MONSTER_PAUSE.get() * 20L
                ? Verdict.REPOS : Verdict.OUI;
        }
        if (!PetSettings.ROB_PLAYERS.get() || robbed.isCreative()) {
            return Verdict.INTERDIT;
        }
        if (mates(master, robbed)) {
            return Verdict.COMPAGNON;
        }
        for (ServerPlayer one : List.of(master, robbed)) {
            if (StartIsle.holds(one.serverLevel(), one.blockPosition())
                    || !Voyages.awayFromPorts(one.serverLevel(), one.getX(), one.getZ())) {
                return Verdict.ABRI;
            }
        }
        if (IsleGuard.sheltered(robbed)) {
            return Verdict.CHEZ_LUI;
        }
        PetLedger ledger = PetLedger.of(master.server);
        long now = System.currentTimeMillis();
        return Larceny.pause(since(now, ledger.peek(master.getUUID()).robbed), since(now, ledger.peek(robbed.getUUID()).victim),
            PetSettings.THIEF_PAUSE.get(), PetSettings.VICTIM_PAUSE.get());
    }

    private static long since(long now, long then) {
        return then == 0 ? -1 : Math.max(0, now - then);
    }

    /** Il l'a rejoint : la main dans la poche. */
    static void rob(ServerPlayer master, Pet pet, LivingEntity victim) {
        if (victim instanceof ServerPlayer robbed) {
            // Le temps de sa course, la victime a pu gagner un abri, ou un autre singe passer avant.
            Verdict verdict = judgeAgain(master, pet, robbed);
            if (verdict != Verdict.OUI) {
                tell(master, verdict.words(), ChatFormatting.RED);
                return;
            }
            pickPlayer(master, pet, robbed);
        } else if (victim instanceof Mob mob && pickpocket(mob)) {
            pickMob(master, pet, mob);
        }
    }

    private static Verdict judgeAgain(ServerPlayer master, Pet pet, ServerPlayer robbed) {
        Verdict verdict = judge(master, pet, robbed);
        return verdict == Verdict.CHARGE || verdict == Verdict.TROP_LOIN ? Verdict.OUI : verdict;
    }

    private static void pickPlayer(ServerPlayer master, Pet pet, ServerPlayer robbed) {
        Inventory bag = robbed.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int slot = Larceny.FIRST; slot < Larceny.END; slot++) {
            ItemStack there = bag.getItem(slot);
            if (!there.isEmpty() && Larceny.within(slot, there.getMaxStackSize(), there.hasTag())) {
                slots.add(slot);
            }
        }
        if (slots.isEmpty()) {
            tell(master, robbed.getScoreboardName() + " n'a rien dans les poches.", ChatFormatting.GRAY);
            return;
        }
        int slot = slots.get(master.getRandom().nextInt(slots.size()));
        ItemStack what = bag.removeItem(slot, Larceny.handful(bag.getItem(slot).getCount(), PetSettings.HANDFUL.get()));
        robbed.containerMenu.broadcastChanges();
        pet.take(what, true);
        PetLedger ledger = PetLedger.of(master.server);
        long now = System.currentTimeMillis();
        ledger.keeper(master.getUUID()).robbed = now;
        ledger.keeper(robbed.getUUID()).victim = now;
        ledger.setDirty();
        String said = what.getCount() + " × " + what.getHoverName().getString();
        robbed.sendSystemMessage(Component.literal("Un singe vous chipe " + said + " ! Frappez-le avant qu'il rejoigne son maître.")
            .withStyle(ChatFormatting.RED));
        robbed.playNotifySound(SoundEvents.FOX_SCREECH, SoundSource.NEUTRAL, 1, 1.4f);
        tell(master, pet.getName().getString() + " a pris " + said + " à " + robbed.getScoreboardName() + ".", ChatFormatting.GOLD);
        if (!Reputation.of(robbed).wanted()) {
            Reputation.alone(master, Act.LARCIN);
        }
        Waterline.LOGGER.info("familiers : le singe de {} prend {} à {}", master.getScoreboardName(), said,
            robbed.getScoreboardName());
    }

    private static void pickMob(ServerPlayer master, Pet pet, Mob mob) {
        mob.getPersistentData().putBoolean(ROBBED, true);
        WATCHES.get(master.getUUID()).mobRobbed = master.level().getGameTime();
        ItemStack what = ItemStack.EMPTY;
        if (mob instanceof Sailor sailor) {
            what = new ItemStack(PortRegistry.DOUBLOON.get(), 1 + master.getRandom().nextInt(3));
            if (!sailor.pirate()) {
                Reputation.alone(master, Act.LARCIN);
            }
        } else {
            ServerLevel level = master.serverLevel();
            List<ItemStack> pockets = new ArrayList<>(level.getServer().getLootData().getLootTable(mob.getLootTable())
                .getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(master))
                    .withOptionalParameter(LootContextParams.KILLER_ENTITY, master)
                    .withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, master)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, master).create(LootContextParamSets.ENTITY)));
            pockets.removeIf(ItemStack::isEmpty);
            if (!pockets.isEmpty()) {
                what = pockets.get(master.getRandom().nextInt(pockets.size())).split(1);
            }
        }
        if (what.isEmpty()) {
            tell(master, mob.getName().getString() + " n'avait rien.", ChatFormatting.GRAY);
        } else {
            pet.take(what, false);
        }
    }

    /** On l'a frappé : il ne travaille plus pendant un moment. */
    static void sulk(ServerPlayer master, Pet pet, Entity by) {
        PetLedger ledger = PetLedger.of(master.server);
        Kept kept = ledger.keeper(master.getUUID()).pets.get(pet.species());
        if (kept != null) {
            kept.sulks = master.server.overworld().getGameTime() + PetSettings.SULK.get() * 20L;
            ledger.setDirty();
        }
        tell(master, by.getName().getString() + " a frappé " + pet.getName().getString() + " : il boude sur votre épaule.",
            ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ le perroquet monte la garde

    private static void watch(ServerPlayer master, Pet pet, Watch watch) {
        long now = master.level().getGameTime();
        if (now - watch.cried < CRY_EVERY || StartIsle.holds(master.serverLevel(), master.blockPosition())) {
            return;
        }
        watch.seen.values().removeIf(until -> until < now);
        double reach = PetSettings.WATCH.get();
        LivingEntity near = master.level().getEntitiesOfClass(LivingEntity.class, master.getBoundingBox().inflate(reach, 10, reach),
                one -> !watch.seen.containsKey(one.getUUID()) && stranger(master, one)).stream()
            .min(Comparator.comparingDouble(master::distanceToSqr)).orElse(null);
        if (near != null) {
            watch.seen.put(near.getUUID(), now + CRY_AGAIN);
            boolean someone = near instanceof Player;
            cry(master, pet, watch, now, someone ? CryView.Kind.STRANGER : CryView.Kind.ENEMY,
                someone ? Component.literal("Un inconnu") : near.getType().getDescription(), near.getX(), near.getZ());
            return;
        }
        if (now % 40 < 10 && PetSettings.SAILS.get() > 0) {
            sail(master, pet, watch, now);
        }
    }

    /** Accroupi ou invisible, un joueur passe sans un cri. */
    private static boolean stranger(ServerPlayer master, LivingEntity one) {
        if (one instanceof Player player) {
            return player != master && !player.isSpectator() && !player.isCreative() && !player.isCrouching()
                && !player.isInvisible() && !mates(master, player);
        }
        return one.isAlive() && (one instanceof Enemy || one instanceof Sailor sailor && sailor.pirate())
            && (master.hasLineOfSight(one) || one instanceof Mob mob && mob.getTarget() == master);
    }

    private static void sail(ServerPlayer master, Pet pet, Watch watch, long now) {
        ServerLevel level = master.serverLevel();
        String dimension = VSGameUtilsKt.getDimensionId(level);
        long mine = Voyages.under(master).map(LoadedServerShip::getId).orElse(-1L);
        CrewLedger crews = CrewLedger.of(master.server);
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            var at = ship.getTransform().getPositionInWorld();
            double apart = Math.hypot(at.x() - master.getX(), at.z() - master.getZ());
            if (ship.getId() == mine || !dimension.equals(ship.getChunkClaimDimension()) || watch.seen.containsKey(ship.getId())
                    || apart < 40 || apart > PetSettings.SAILS.get() || ship.getVelocity().length() < 0.5
                    || crews.masterOf(ship.getId()).filter(owner -> owner.equals(master.getUUID())
                        || crews.roster().together(owner, master.getUUID())).isPresent()) {
                continue;
            }
            watch.seen.put(ship.getId(), now + SAIL_AGAIN);
            cry(master, pet, watch, now, CryView.Kind.SAIL, Component.literal("Une voile"), at.x(), at.z());
            return;
        }
    }

    /** Une carte sous le cadran du vent, et un cri. */
    private static void cry(ServerPlayer master, Pet pet, Watch watch, long now, CryView.Kind kind, Component what, double x, double z) {
        watch.cried = now;
        WaterlineNetwork.show(master, new CryView(kind, what, pet.coat(), x, z));
        master.playNotifySound(SoundEvents.PARROT_AMBIENT, SoundSource.NEUTRAL, 1, 1.3f);
        Waterline.LOGGER.debug("familiers : le perroquet de {} voit {}", master.getScoreboardName(), what.getString());
    }

    // ------------------------------------------------------------------ le bernard-l'ermite fouille

    private static void dig(ServerPlayer master, Pet pet, Watch watch) {
        ServerLevel level = master.serverLevel();
        long now = level.getGameTime();
        if (pet.aboard() || now - watch.dug < PetSettings.DIG_PAUSE.get() * 20L || !master.onGround()
                || watch.dugAt != null && watch.dugAt.distanceTo(master.position()) < FRESH || left(master) <= 0) {
            return;
        }
        RandomSource dice = level.getRandom();
        for (int tries = 0; tries < 12; tries++) {
            BlockPos at = master.blockPosition().offset(dice.nextInt(13) - 6, 0, dice.nextInt(13) - 6);
            for (int down = 2; down >= -3; down--) {
                BlockPos sand = at.above(down);
                if (shore(level, sand)) {
                    watch.dug = now;
                    watch.dugAt = master.position();
                    pet.dig(sand);
                    return;
                }
            }
        }
    }

    /** Du sable ou du gravier à l'air, au bord de la mer. */
    private static boolean shore(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).is(BlockTags.SAND) && level.getBlockState(at.above()).isAir()
            && Math.abs(at.getY() - level.getSeaLevel()) < 6
            && (level.getBiome(at).is(BiomeTags.IS_BEACH) || level.getBiome(at).is(BiomeTags.IS_OCEAN)
                || level.getBiome(at).is(BiomeTags.IS_DEEP_OCEAN));
    }

    private static int left(ServerPlayer master) {
        Keeper keeper = PetLedger.of(master.server).peek(master.getUUID());
        long today = master.server.overworld().getDayTime() / 24000;
        return PetSettings.DIGS.get() - (keeper.day == today ? keeper.digs : 0);
    }

    static ItemStack unearth(ServerPlayer master, Pet pet) {
        PetLedger ledger = PetLedger.of(master.server);
        Keeper keeper = ledger.keeper(master.getUUID());
        long today = master.server.overworld().getDayTime() / 24000;
        keeper.digs = keeper.day == today ? keeper.digs + 1 : 1;
        keeper.day = today;
        ledger.setDirty();
        List<ItemStack> found = master.server.getLootData().getLootTable(FINDS).getRandomItems(
            new LootParams.Builder(master.serverLevel()).withParameter(LootContextParams.ORIGIN, pet.position())
                .withParameter(LootContextParams.THIS_ENTITY, pet).create(LootContextParamSets.GIFT));
        return found.isEmpty() ? ItemStack.EMPTY : found.get(0);
    }

    // ------------------------------------------------------------------ les croiser

    /** Ils viennent près des joueurs et s'effacent derrière eux, comme les bêtes de passage. */
    private static void passing(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        RandomSource dice = level.getRandom();
        if (level.dimension() != Level.OVERWORLD || PetSettings.WILD.get() == 0
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        for (int tries = 0; tries < WILD_TRIES && !appear(level, player, dice); tries++) { }
    }

    /** Un endroit au hasard, et qui y vit. Vrai si une bête y paraît. */
    private static boolean appear(ServerLevel level, ServerPlayer player, RandomSource dice) {
        double way = dice.nextDouble() * 2 * Math.PI;
        double far = 22 + dice.nextInt(26);
        BlockPos at = new BlockPos(Mth.floor(player.getX() + far * Math.sin(way)), 0, Mth.floor(player.getZ() + far * Math.cos(way)));
        if (!level.isPositionEntityTicking(at)) {
            return false;
        }
        at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        if (!level.getFluidState(at.below()).isEmpty() || StartIsle.holds(level, at)) {
            return false;
        }
        Species species = dweller(level, at, dice);
        if (species != null && level.getEntitiesOfClass(Pet.class, new AABB(at).inflate(WILD_AROUND),
                one -> !one.owned() && one.species() == species).size() < PetSettings.WILD.get()) {
            return Pet.wild(level, species, at) != null;
        }
        return false;
    }

    /** Qui peut vivre là, ou personne. */
    private static Species dweller(ServerLevel level, BlockPos at, RandomSource dice) {
        var biome = level.getBiome(at);
        if (shore(level, at.below())) {
            return dice.nextInt(3) == 0 ? Species.ERMITE : null;
        }
        boolean soil = level.getBlockState(at.below()).is(BlockTags.DIRT);
        if (soil && biome.is(BiomeTags.IS_JUNGLE)) {
            return dice.nextInt(3) > 0 ? null : dice.nextBoolean() ? Species.SINGE : Species.PERROQUET;
        }
        return soil && biome.is(BiomeTags.IS_SAVANNA) && dice.nextInt(4) == 0 ? Species.PERROQUET : null;
    }
}

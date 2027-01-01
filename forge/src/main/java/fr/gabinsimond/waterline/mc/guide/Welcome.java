package fr.gabinsimond.waterline.mc.guide;

import fr.gabinsimond.waterline.core.guide.FirstStep;
import fr.gabinsimond.waterline.core.guide.FirstSteps;
import fr.gabinsimond.waterline.core.port.Dweller;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.guide.WelcomeLedger.Entry;
import fr.gabinsimond.waterline.mc.guide.WelcomeLedger.Guide;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import fr.gabinsimond.waterline.mc.net.ContractView.Target;
import fr.gabinsimond.waterline.mc.net.StepView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.net.WelcomeView;
import fr.gabinsimond.waterline.mc.net.WelcomeView.Offer;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Desk;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.town.Islanders;
import fr.gabinsimond.waterline.mc.town.Townsfolk;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * L'accueil d'un joueur : les règles d'abord, puis les gens du port le mènent à sa première paie.
 *
 * <p>Le guide regarde ce qui est fait au lieu de le demander : contrat pris, canot en main, carte ouverte.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Welcome {

    /** Tant que les règles attendent, l'écran revient : un autre a pu prendre sa place. */
    private static final int REMIND = 100;

    /** Ce que chacun a sous les yeux, pour n'envoyer que ce qui change. */
    private static final Map<ServerPlayer, StepView> SHOWN = new WeakHashMap<>();

    /** Ceux à qui l'on montre le chemin d'une barque, et depuis quel tick. */
    private static final Map<ServerPlayer, Integer> SEEKING = new WeakHashMap<>();

    /** On cesse de montrer le ponton après ce temps, en ticks. */
    private static final int SEEK = 20 * 60 * 5;

    private Welcome() {}

    // ------------------------------------------------------------------ les règles

    private static boolean due(ServerPlayer player) {
        return player.server.isDedicatedServer() && WelcomeSettings.RULES.get()
            && WelcomeLedger.of(player.server).of(player.getUUID()).edition() < WelcomeSettings.EDITION.get();
    }

    private static void show(ServerPlayer player) {
        String notice = ModList.get().isLoaded("grieflogger") ? WelcomeSettings.NOTICE.get() : "";
        Entry entry = WelcomeLedger.of(player.server).of(player.getUUID());
        Offer offer = !mayGuide(player) ? Offer.NONE : entry.guide() == Guide.ON ? Offer.STOP : Offer.START;
        WaterlineNetwork.show(player, new WelcomeView(WelcomeSettings.EDITION.get(),
            List.copyOf(WelcomeSettings.LINES.get()), notice, due(player), offer));
    }

    /** Ce que le joueur a répondu à l'écran. Les règles ont pu changer pendant qu'il les lisait. */
    public static void answer(ServerPlayer player, int edition, boolean guided) {
        if (due(player)) {
            if (edition != WelcomeSettings.EDITION.get()) {
                show(player);
                return;
            }
            WelcomeLedger ledger = WelcomeLedger.of(player.server);
            ledger.write(player.getUUID(), ledger.of(player.getUUID()).accepted(edition));
            Waterline.LOGGER.info("règles, édition {}, acceptées par {}", edition, player.getScoreboardName());
        }
        guide(player, guided);
    }

    // ------------------------------------------------------------------ le guide

    /** Un marin qui a déjà livré n'a plus rien à y apprendre. */
    private static boolean mayGuide(ServerPlayer player) {
        return WelcomeSettings.GUIDE.get()
            && WelcomeLedger.of(player.server).of(player.getUUID()).guide() != Guide.DONE
            && PortLedger.of(player.server).honouredBy(player.getUUID()) == 0
            && board(player).isPresent();
    }

    private static void guide(ServerPlayer player, boolean on) {
        WelcomeLedger ledger = WelcomeLedger.of(player.server);
        Entry entry = ledger.of(player.getUUID());
        if (entry.guide() != Guide.DONE) {
            ledger.write(player.getUUID(), entry.with(on && mayGuide(player) ? Guide.ON : Guide.OFF));
        }
        follow(player);
    }

    private static Outcome toggle(ServerPlayer player, boolean on) {
        if (due(player)) {
            show(player);
            return Ports.no("Les règles d'abord.");
        }
        if (on && !mayGuide(player)) {
            return Ports.no("Vous n'avez plus besoin de guide.");
        }
        guide(player, on);
        return Ports.yes(on ? "On vous guide de nouveau." : "Guide rangé. Pour le revoir : /guide reprendre");
    }

    private static Optional<Target> board(ServerPlayer player) {
        return Ports.nearest(player).map(desk -> new Target(desk.relay() ? "Tableau de l'île"
            : "Tableau de " + desk.title(), desk.board().getX(), desk.board().getZ()));
    }

    /** Un port sans habitants, posé par un opérateur, n'a personne à qui parler. */
    private static Optional<FirstStep> step(ServerPlayer player, Entry entry) {
        PortLedger ledger = PortLedger.of(player.server);
        boolean deserted = Ports.nearest(player).map(desk -> desk.relay()
            ? Islanders.host(player.serverLevel(), desk.board()).isEmpty() : ledger.works(desk.port()).isEmpty()).orElse(true);
        return new FirstSteps(entry.talked() || deserted, ledger.current(player.getUUID()).isPresent(),
            entry.afloat(), entry.chart(), ledger.honouredBy(player.getUUID()) > 0).current();
    }

    private static StepView card(FirstStep step, Component hint, Optional<Target> target) {
        return new StepView("Premiers pas", step.number(), FirstStep.values().length, hint, target);
    }

    /** Vrai si le guide des premiers pas accompagne ce joueur. */
    public static boolean guided(ServerPlayer player) {
        return WelcomeSettings.GUIDE.get()
            && WelcomeLedger.of(player.server).of(player.getUUID()).guide() == Guide.ON;
    }

    /** À appeler quand ce que montre le coin de l'écran vient de changer. */
    public static void refresh(ServerPlayer player) {
        follow(player);
    }

    /** Il a demandé où prendre une barque : la flèche l'y mène, quoi que dise le guide. */
    public static void seek(ServerPlayer player) {
        if (Ferryman.nearest(player).isPresent()) {
            SEEKING.put(player, player.tickCount);
            follow(player);
        }
    }

    private static Optional<Target> pier(ServerPlayer player) {
        return Ferryman.nearest(player).map(at -> new Target("Ponton des barques", at.getX(), at.getZ()));
    }

    /** Vide dès qu'il est à bord, loin de l'île, ou qu'il a eu le temps d'y aller. */
    private static Optional<StepView> sought(ServerPlayer player) {
        Integer since = SEEKING.get(player);
        Optional<Target> pier = since == null || player.getVehicle() instanceof Boat || player.tickCount - since > SEEK
            || player.tickCount < since ? Optional.empty() : pier(player);
        if (pier.isEmpty()) {
            SEEKING.remove(player);
        }
        return pier.map(at -> new StepView("Prendre une barque", 1, 0, AFLOAT, Optional.of(at)));
    }

    private static final Component AFLOAT = Component.literal("Une barque libre attend au ponton. Montez dedans : ")
        .append(Component.keybind("key.use")).append(".");

    private static StepView view(ServerPlayer player, FirstStep step) {
        Optional<Target> board = board(player);
        if (board.isEmpty()) {
            return StepView.NOTHING;
        }
        return switch (step) {
            case PARLER -> {
                Desk desk = Ports.nearest(player).orElseThrow();
                if (desk.relay()) {
                    Target host = Islanders.host(player.serverLevel(), desk.board())
                        .map(one -> new Target(one.getName().getString(), one.getBlockX(), one.getBlockZ())).orElseThrow();
                    yield card(step, Component.literal("Allez voir " + host.name() + ". ")
                        .append(Component.keybind("key.use")).append(" pour lui parler."), Optional.of(host));
                }
                Harbour port = desk.port();
                Optional<Target> host = Townsfolk.find(player.serverLevel(), port, Dweller.MAITRE_DU_PORT)
                    .map(one -> new Target(one.getName().getString(), one.getBlockX(), one.getBlockZ()));
                yield card(step, Component.literal("Allez voir "
                    + Dweller.MAITRE_DU_PORT.name(port) + ", à la capitainerie. ")
                    .append(Component.keybind("key.use")).append(" pour lui parler."), host.or(() -> board));
            }
            case CONTRAT -> card(step, Component.literal(
                "Au tableau, prenez le Courrier : il voyage en canot."), board);
            case CANOT -> pier(player).map(at -> card(step, AFLOAT, Optional.of(at))).orElseGet(() ->
                card(step, Component.literal("Au même tableau, bouton Comptoir : le canot est offert."), board));
            case CARTE -> card(step, Component.literal("Ouvrez la carte avec ")
                .append(Component.keybind("key.waterline.chart")).append(" et repérez l'autre port."),
                Optional.empty());
            case LIVRER -> card(step, Component.literal(Ports.errand(player)),
                Ports.heading(player));
        };
    }

    private static void follow(ServerPlayer player) {
        WelcomeLedger ledger = WelcomeLedger.of(player.server);
        Entry entry = ledger.of(player.getUUID());
        StepView view = StepView.NOTHING;
        if (entry.guide() == Guide.ON && WelcomeSettings.GUIDE.get() && !due(player)) {
            if (!entry.afloat() && (player.getInventory().contains(ItemTags.BOATS)
                    || player.getVehicle() instanceof Boat)) {
                entry = entry.embarked();
                ledger.write(player.getUUID(), entry);
            }
            FirstStep step = step(player, entry).orElse(null);
            if (step == null) {
                ledger.write(player.getUUID(), entry.with(Guide.DONE));
                graduate(player);
            } else {
                view = view(player, step);
            }
        }
        if (!due(player)) { // une histoire commencée passe devant : elle finit par mener au même tableau
            view = sought(player).or(() -> Quests.reminder(player)).orElse(view);
        }
        if (!view.equals(SHOWN.getOrDefault(player, StepView.NOTHING))) {
            SHOWN.put(player, view);
            WaterlineNetwork.show(player, view);
        }
    }

    private static void graduate(ServerPlayer player) {
        int bonus = WelcomeSettings.BONUS.get();
        if (bonus > 0) {
            Goods.pay(player, bonus);
        }
        player.sendSystemMessage(Component.literal("Vous voilà marin."
            + (bonus > 0 ? " Le port vous offre " + bonus + " doublons." : "")).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal(
            "Et après : /comptoir cours pour commercer, /equipage pour s'associer, /couronne pour régner."));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1);
        Waterline.LOGGER.info("premiers pas terminés par {}", player.getScoreboardName());
    }

    // ------------------------------------------------------------------ ce que fait le joueur

    /** Ce qu'un habitant dit à un nouveau venu, ou vide s'il n'est pas guidé. */
    public static Optional<String> counsel(ServerPlayer player, Dweller role, Harbour port) {
        WelcomeLedger ledger = WelcomeLedger.of(player.server);
        Entry entry = ledger.of(player.getUUID());
        FirstStep step = entry.guide() == Guide.ON && WelcomeSettings.GUIDE.get()
            ? step(player, entry).orElse(null) : null;
        if (step == null) {
            return Optional.empty();
        }
        String host = Dweller.MAITRE_DU_PORT.name(port);
        if (role != Dweller.MAITRE_DU_PORT) {
            return step == FirstStep.PARLER
                ? Optional.of("Nouveau ici ? Voyez " + host + ", à la capitainerie.") : Optional.empty();
        }
        if (step == FirstStep.PARLER) {
            ledger.write(player.getUUID(), entry.spoke());
            follow(player);
        }
        return Optional.of(switch (step) {
            case PARLER -> "Bienvenue à " + port.title() + ". Ici, on gagne sa vie en mer. Le tableau du quai "
                + "affiche trois contrats : commencez par le courrier.";
            case CONTRAT -> "Le tableau est sur le quai. Prenez le courrier, rien ne presse.";
            case CANOT -> "Des lettres, et pas de canot ? Le comptoir vous en offre un.";
            case CARTE -> "Regardez la carte avant de partir. La mer ne prévient pas.";
            case LIVRER -> Ports.errand(player);
        });
    }

    /** Ce que dit celui qui accueille sur l'île de départ, ou vide si ce joueur n'est pas guidé. */
    public static Optional<String> greet(ServerPlayer player) {
        WelcomeLedger ledger = WelcomeLedger.of(player.server);
        Entry entry = ledger.of(player.getUUID());
        FirstStep step = entry.guide() == Guide.ON && WelcomeSettings.GUIDE.get()
            ? step(player, entry).orElse(null) : null;
        if (step == FirstStep.PARLER) {
            ledger.write(player.getUUID(), entry.spoke());
            follow(player);
        }
        return Optional.ofNullable(step).map(now -> switch (now) {
            case PARLER -> "Te voilà réveillé, moussaillon. Le tableau est juste là : prends le courrier, "
                + Dweller.MAITRE_DU_PORT.name(Harbour.BRAISE) + " l'attend à " + Harbour.BRAISE.title() + ".";
            case CONTRAT -> "Le tableau, à côté de moi. Prends le courrier, rien ne presse.";
            case CANOT -> "Une barque attend au ponton, elle est à qui la prend. Suis la flèche.";
            case CARTE -> "Regarde la carte avant de ramer. La mer ne prévient pas.";
            case LIVRER -> Ports.errand(player);
        });
    }

    /** Il vient d'ouvrir la carte des mers. */
    public static void read(ServerPlayer player) {
        WelcomeLedger ledger = WelcomeLedger.of(player.server);
        Entry entry = ledger.of(player.getUUID());
        // Compté seulement quand on la lui demande : ouverte par curiosité, elle n'a pas montré la route.
        if (entry.guide() == Guide.ON && !entry.chart()
                && step(player, entry).filter(step -> step == FirstStep.CARTE).isPresent()) {
            ledger.write(player.getUUID(), entry.read());
            follow(player);
        }
    }

    // ------------------------------------------------------------------ événements

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (due(player)) {
            show(player);
        } else if (WelcomeLedger.of(player.server).of(player.getUUID()).guide() == Guide.NEW) {
            guide(player, true); // sans règles à accepter, en solo surtout, le guide se propose seul
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) {
            return;
        }
        if (due(player)) {
            if (player.tickCount % REMIND == 0) {
                show(player);
            }
            return;
        }
        follow(player);
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("guide")
            .executes(ctx -> {
                show(ctx.getSource().getPlayerOrException());
                return 1;
            })
            .then(Commands.literal("reprendre").executes(ctx -> say(ctx.getSource().getPlayerOrException(), true)))
            .then(Commands.literal("ranger").executes(ctx -> say(ctx.getSource().getPlayerOrException(), false))));
    }

    private static int say(ServerPlayer player, boolean on) {
        Outcome outcome = toggle(player, on);
        player.sendSystemMessage(Component.literal(outcome.message()));
        return outcome.done() ? 1 : 0;
    }
}

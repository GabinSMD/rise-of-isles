package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.crew.Muster;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.mc.crew.Names;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.net.ContractView.Target;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import org.joml.Vector3dc;

/** Ce qu'on dit à ses marins, et à la taverne pour en trouver. Les mêmes ordres se tapent, voir {@code /ordres}. */
public final class HandsTalk {

    /** Du tableau vers le large : au bout du ponton, là où il y a du fond et où l'on livre encore. */
    private static final int BERTH = 55;
    private static final int ISLES = 5;

    private HandsTalk() {}

    // ------------------------------------------------------------------ la taverne

    /** La réponse à ajouter chez un tavernier. */
    public static Talk.Reply tavern(boolean main, Function<ServerPlayer, Talk.Page> back) {
        return new Talk.Reply("Engager un marin", main, player -> board(player, back));
    }

    private static Talk.Page board(ServerPlayer player, Function<ServerPlayer, Talk.Page> back) {
        Optional<String> full = Hands.full(player);
        List<Talk.Reply> replies = new ArrayList<>();
        if (full.isEmpty()) {
            for (Duty duty : Duty.values()) {
                String title = duty.title(false);
                replies.add(Talk.ask(Character.toUpperCase(title.charAt(0)) + title.substring(1) + ", " + Hands.fee(duty),
                    who -> candidate(who, duty, back)));
            }
        }
        replies.add(Talk.ask("Retour", back));
        int left = HandsSettings.MOST.get() - HandsLedger.of(player.server).handsOf(player.getUUID()).size();
        return new Talk.Page(full.orElseGet(() -> "Des bras ? J'ai ça. Dites-moi le métier : la prime est en doublons, et vous en "
            + "avez " + Goods.purse(player) + ". Il vous reste " + left + (left > 1 ? " places." : " place.")), replies);
    }

    private static Talk.Page candidate(ServerPlayer player, Duty duty, Function<ServerPlayer, Talk.Page> back) {
        Muster.Recruit recruit = Hands.candidate(player, duty);
        int wage = HandsSettings.WAGE.get();
        return new Talk.Page("Voici " + recruit.title() + ". « " + duty.pitch() + " » C'est " + Hands.fee(duty)
            + " doublons" + (wage > 0 ? ", puis " + wage + " toutes les " + HandsSettings.WAGE_MINUTES.get() + " minutes en mer."
                : "."),
            List.of(new Talk.Reply("Engager", true, who -> {
                Ports.Outcome outcome = Hands.enlist(who, recruit, false);
                return new Talk.Page(outcome.message(), List.of(Talk.ask("Un autre marin", again -> board(again, back)), Talk.bye()));
            }), Talk.ask("Quelqu'un d'autre", who -> candidate(who, duty, back)), Talk.ask("Retour", who -> board(who, back))));
    }

    // ------------------------------------------------------------------ à bord

    static void open(ServerPlayer player, Shipmate one) {
        if (!one.ours(player)) {
            Talk.show(player, one, new Talk.Page("Je sers " + Names.of(player.server, one.captain()) + ", et personne d'autre.",
                List.of(Talk.bye())));
            return;
        }
        crew(one).ifPresent(crew -> Talk.show(player, one, page(crew, one, greeting(crew, one))));
    }

    /** La page de tous les ordres, d'où qu'on soit à bord. Rend pourquoi elle ne s'ouvre pas, ou vide. */
    public static Optional<String> open(ServerPlayer player) {
        ShipHands crew = Hands.serving(player).orElse(null);
        Shipmate nearest = crew == null ? null : crew.bodies.values().stream()
            .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (nearest == null) {
            return Optional.of(HandsLedger.of(player.server).handsOf(player.getUUID()).isEmpty()
                ? "Vous n'avez pas de marin. On en engage à la taverne." : "Vos marins ne sont pas là. Prenez la barre de votre navire.");
        }
        Talk.show(player, nearest, all(crew, nearest, "À vos ordres, capitaine."));
        return Optional.empty();
    }

    private static Optional<ShipHands> crew(Shipmate one) {
        ServerPlayer captain = one.getServer().getPlayerList().getPlayer(one.captain());
        return captain == null ? Optional.empty() : Hands.serving(captain);
    }

    private static String greeting(ShipHands crew, Shipmate one) {
        return switch (one.hand().duty) {
            case TIMONIER -> "Capitaine. " + (crew.helm.underway() ? "On fait route." : "Où va-t-on ?");
            case GABIER -> "Capitaine. " + crew.deck.yards.size() + " voiles, et "
                + stock(crew.deck.count(stack -> stack.is(ItemTags.WOOL)), "laine") + " pour les recoudre.";
            case CANONNIER -> "Capitaine. " + crew.deck.guns.size() + " pièces, "
                + crew.deck.count(stack -> stack.is(GunneryRegistry.POWDER.get())) + " gargousses et "
                + crew.deck.count(stack -> stack.is(GunneryRegistry.SHOT.get())) + " boulets dans les coffres. " + crew.fire.words;
            case CHARPENTIER -> "Capitaine. " + holes(crew.deck.wounds().size()) + ", et "
                + stock(crew.deck.count(stack -> stack.is(ItemTags.PLANKS)), "planche") + " dans les coffres."
                + (crew.deck.pumps.isEmpty() ? " Il nous faudrait une pompe." : "");
            case SABREUR -> "Je garde le pont, capitaine. Sautez à l'abordage, je vous suis.";
        };
    }

    private static String stock(int count, String thing) {
        return count == 0 ? "aucune " + thing : count + " " + thing + (count > 1 ? "s" : "");
    }

    private static String holes(int count) {
        return count == 0 ? "La coque est saine" : count == 1 ? "Un bloc à remettre" : count + " blocs à remettre";
    }

    private static Talk.Page page(ShipHands crew, Shipmate one, String said) {
        List<Talk.Reply> replies = new ArrayList<>();
        switch (one.hand().duty) {
            case TIMONIER -> replies.addAll(course(crew, one));
            case GABIER -> replies.addAll(sails(crew, one));
            case CANONNIER -> replies.addAll(fire(crew, one));
            default -> { }
        }
        replies.add(Talk.ask("Autres ordres", who -> all(crew, one, "À vos ordres.")));
        replies.add(Talk.ask("Je vous débarque", who -> dismiss(crew, one)));
        replies.add(Talk.bye());
        return new Talk.Page(said, replies);
    }

    /** Tous les ordres que ceux du bord savent exécuter. */
    private static Talk.Page all(ShipHands crew, Shipmate one, String said) {
        List<Talk.Reply> replies = new ArrayList<>();
        if (crew.of(Duty.TIMONIER).isPresent()) {
            replies.add(new Talk.Reply("Le cap", true, who -> new Talk.Page("Quel cap, capitaine ?", with(course(crew, one), crew, one))));
        }
        if (crew.of(Duty.GABIER).isPresent()) {
            replies.add(Talk.ask("Les voiles", who -> new Talk.Page("Et la toile ?", with(sails(crew, one), crew, one))));
        }
        if (crew.of(Duty.CANONNIER).isPresent()) {
            replies.add(Talk.ask("Les canons", who -> new Talk.Page(crew.fire.words, with(fire(crew, one), crew, one))));
        }
        replies.add(Talk.ask("Où en est-on ?", who -> all(crew, one, report(crew))));
        replies.add(Talk.bye());
        return new Talk.Page(said, replies);
    }

    private static List<Talk.Reply> with(List<Talk.Reply> replies, ShipHands crew, Shipmate one) {
        List<Talk.Reply> more = new ArrayList<>(replies);
        more.add(Talk.ask("Retour", who -> all(crew, one, "À vos ordres.")));
        return more;
    }

    private static String report(ShipHands crew) {
        StringBuilder text = new StringBuilder();
        crew.bodies.values().forEach(one -> text.append(text.isEmpty() ? "" : ". ").append(one.hand().name).append(" ").append(
            one.doing.isEmpty() ? "arrive" : one.doing.startsWith("à ") || one.doing.startsWith("cap ") || one.doing.startsWith("en ")
                || one.doing.startsWith("au ") || one.doing.startsWith("pièces") ? ": " + one.doing : one.doing));
        return text.append(".").toString();
    }

    /** Une réponse qui donne un ordre, puis rend la parole au marin. */
    private static Talk.Reply order(String words, Shipmate one, ShipHands crew, Supplier<String> order) {
        return Talk.ask(words, who -> new Talk.Page(order.get(), List.of(
            Talk.ask("Autre chose", again -> all(crew, one, "À vos ordres.")), Talk.bye())));
    }

    // ------------------------------------------------------------------ le cap

    private static List<Talk.Reply> course(ShipHands crew, Shipmate one) {
        List<Talk.Reply> replies = new ArrayList<>();
        replies.add(new Talk.Reply("Mettre le cap", true, who -> places(who, crew, one)));
        if (crew.helm.underway()) {
            replies.add(order("En panne", one, crew, crew.helm::heaveTo));
        } else if (crew.helm.hasGoal()) {
            replies.add(order("Reprendre la route", one, crew, crew.helm::resume));
        }
        replies.add(order("Tout droit", one, crew, crew.helm::straight));
        if (!crew.ship.isStatic()) {
            replies.add(order("Mouiller", one, crew, crew.helm::anchor));
        }
        replies.add(order("Je prends la barre", one, crew, crew.helm::handOver));
        return replies;
    }

    private static Talk.Page places(ServerPlayer player, ShipHands crew, Shipmate one) {
        List<Talk.Reply> replies = new ArrayList<>();
        goal(player, crew, "contrat").ifPresent(goal -> replies.add(
            new Talk.Reply("Mon contrat", true, who -> sail(crew, one, goal))));
        for (String id : List.of("braise", "galet", "depart")) {
            goal(player, crew, id).ifPresent(goal -> replies.add(Talk.ask(goal.title(), who -> sail(crew, one, goal))));
        }
        replies.add(Talk.ask("Une île", who -> isles(who, crew, one)));
        replies.add(Talk.ask("Retour", who -> all(crew, one, "À vos ordres.")));
        return new Talk.Page("Quel cap, capitaine ? Je contourne les terres, et je mouille à l'arrivée.", replies);
    }

    private static Talk.Page isles(ServerPlayer player, ShipHands crew, Shipmate one) {
        List<Talk.Reply> replies = new ArrayList<>();
        ArchipelWorld.of(player.server).ifPresent(world -> world.isles(player.getX(), player.getZ(), 4000).stream()
            .filter(isle -> !isle.id().equals(world.isle(Harbour.BRAISE).id()) && !isle.id().equals(world.isle(Harbour.GALET).id()))
            .sorted(Comparator.comparingDouble(isle -> Math.hypot(isle.x() - player.getX(), isle.z() - player.getZ())))
            .limit(ISLES).forEach(isle -> replies.add(Talk.ask(isle.title(), who -> sail(crew, one, berth(isle))))));
        boolean none = replies.isEmpty();
        replies.add(Talk.ask("Retour", who -> places(who, crew, one)));
        return new Talk.Page(none ? "Je ne connais aucune île par ici." : "Voilà les plus proches, capitaine.", replies);
    }

    private static Talk.Page sail(ShipHands crew, Shipmate one, HelmWork.Goal goal) {
        return new Talk.Page(crew.helm.sail(goal), List.of(Talk.ask("Autre chose", who -> all(crew, one, "À vos ordres.")), Talk.bye()));
    }

    private static HelmWork.Goal berth(Isle isle) {
        return new HelmWork.Goal(isle.title(), isle.port().x() + isle.port().seaX() * (double) BERTH,
            isle.port().z() + isle.port().seaZ() * (double) BERTH);
    }

    /** Un but de navigation d'après son nom : un port, « depart », « contrat », ou l'identifiant d'une île. */
    static Optional<HelmWork.Goal> goal(ServerPlayer player, ShipHands crew, String id) {
        Archipelago world = ArchipelWorld.of(player.server).orElse(null);
        if (world == null) {
            return Optional.empty();
        }
        PortLedger ports = PortLedger.of(player.server);
        if (id.equals("contrat")) {
            Target target = Ports.heading(player).orElse(null);
            if (target == null) {
                return Optional.empty();
            }
            for (Harbour harbour : Harbour.values()) {
                if (harbour.title().equals(target.name())) {
                    return goal(player, crew, harbour.id());
                }
            }
            return Optional.of(new HelmWork.Goal(target.name(), target.x(), target.z()));
        }
        if (id.equals("depart")) {
            return ports.relay().filter(place -> place.dimension() == player.level().dimension())
                .flatMap(place -> roads(crew, place));
        }
        Harbour harbour = Harbour.byId(id).orElse(null);
        if (harbour != null) {
            return ports.where(harbour).filter(place -> place.dimension() == player.level().dimension())
                .map(place -> berth(world.isle(harbour))).map(goal -> new HelmWork.Goal(harbour.title(), goal.x(), goal.z()));
        }
        return world.isles().stream().filter(isle -> isle.id().equals(id)).findFirst().map(HandsTalk::berth);
    }

    /** Le premier endroit de la rade où il y a du fond, en venant du navire. */
    private static Optional<HelmWork.Goal> roads(ShipHands crew, GlobalPos relay) {
        Vector3dc at = crew.ship.getTransform().getPositionInWorld();
        double dx = relay.pos().getX() - at.x();
        double dz = relay.pos().getZ() - at.z();
        double far = Math.hypot(dx, dz);
        double kept = -1;
        for (double along = 0; along < far; along += 4) {
            double x = at.x() + dx * along / far;
            double z = at.z() + dz * along / far;
            if (Roads.neutral(crew.level, x, z)) {
                if (Roads.shallow(crew.level, x, z)) {
                    break;
                }
                if (kept < 0) {
                    kept = along;
                } else if (along - kept > 40) {
                    break;
                }
            }
        }
        double stop = kept < 0 ? -1 : kept + 24;
        return stop < 0 ? Optional.empty() : Optional.of(new HelmWork.Goal(Ports.RELAY, at.x() + dx * stop / far, at.z() + dz * stop / far));
    }

    // ------------------------------------------------------------------ la toile et les pièces

    private static List<Talk.Reply> sails(ShipHands crew, Shipmate one) {
        return List.of(order("Tout hisser", one, crew, () -> trim(crew, DeckWork.Sails.TOUTES)),
            order("La moitié", one, crew, () -> trim(crew, DeckWork.Sails.DEMI)),
            order("Tout affaler", one, crew, () -> trim(crew, DeckWork.Sails.AUCUNE)));
    }

    static String trim(ShipHands crew, DeckWork.Sails order) {
        crew.chores.trim(order);
        return switch (order) {
            case TOUTES -> "Toute la toile, capitaine !";
            case DEMI -> "La moitié de la toile. On ira doucement.";
            case AUCUNE -> "On affale tout.";
        };
    }

    private static List<Talk.Reply> fire(ShipHands crew, Shipmate one) {
        return List.of(order("Nous défendre", one, crew, () -> fire(crew, ShipHands.Fire.DEFENSE)),
            order("Feu à volonté", one, crew, () -> fire(crew, ShipHands.Fire.VOLONTE)),
            order("Cessez le feu", one, crew, () -> fire(crew, ShipHands.Fire.CESSEZ)));
    }

    static String fire(ShipHands crew, ShipHands.Fire order) {
        crew.fire = order;
        return order.words;
    }

    // ------------------------------------------------------------------ partir

    private static Talk.Page dismiss(ShipHands crew, Shipmate one) {
        UUID id = one.hand().id;
        return new Talk.Page("Vous me débarquez pour de bon ? La prime ne se rend pas.", List.of(
            Talk.ask("Oui, adieu", who -> {
                if (!who.getUUID().equals(one.captain())) {
                    return new Talk.Page("Seul mon capitaine peut me débarquer.", List.of(Talk.bye()));
                }
                Hands.discharge(who, id);
                return null;
            }), Talk.ask("Non, restez", who -> page(crew, one, "Merci, capitaine."))));
    }
}

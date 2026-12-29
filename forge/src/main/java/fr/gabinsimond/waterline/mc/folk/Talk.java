package fr.gabinsimond.waterline.mc.folk;

import fr.gabinsimond.waterline.mc.net.TalkView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Une conversation : l'habitant dit une page, le joueur choisit une réponse, et la réponse mène à une autre page ou fait
 * quelque chose. Le serveur tient le fil ; l'écran ne sait que montrer et renvoyer le numéro choisi.
 */
public final class Talk {

    /** Plus loin, on ne s'entend plus. En blocs. */
    public static final double REACH = 8;

    /** Pour fermer l'écran sans avoir choisi. */
    public static final int LEAVE = -1;

    /** @param then ce qui suit : une page, ou {@code null} quand la conversation s'arrête là */
    public record Reply(String words, boolean main, Function<ServerPlayer, Page> then) {}

    public record Page(String text, List<Reply> replies) {}

    private record Open(LivingEntity one, Page page, int turn) {
        Speaker speaker() {
            return (Speaker) one;
        }
    }

    private static final Map<ServerPlayer, Open> OPEN = new WeakHashMap<>();
    private static int turns;

    private Talk() {}

    // ------------------------------------------------------------------ écrire une page

    /** Une question à poser. */
    public static Reply ask(String words, Function<ServerPlayer, Page> then) {
        return new Reply(words, false, then);
    }

    /** Ce pour quoi on est venu le voir : un seul par page, en or. */
    public static Reply main(String words, Consumer<ServerPlayer> deed) {
        return new Reply(words, true, player -> {
            deed.accept(player);
            return null;
        });
    }

    public static Reply bye() {
        return new Reply("Au revoir", false, player -> null);
    }

    // ------------------------------------------------------------------ parler

    public static <T extends LivingEntity & Speaker> void show(ServerPlayer player, T one, Page page) {
        open(player, one, page);
    }

    private static void open(ServerPlayer player, LivingEntity one, Page page) {
        int turn = ++turns;
        OPEN.put(player, new Open(one, page, turn));
        ((Speaker) one).listenTo(player);
        WaterlineNetwork.show(player, new TalkView(turn, one.getId(), one.getName().getString(), page.text(),
            page.replies().stream().map(reply -> new TalkView.Choice(reply.words(), reply.main())).toList()));
    }

    /** Ce que l'écran renvoie. Un clic en retard, sur une page déjà tournée, ne compte pas. */
    public static void answer(ServerPlayer player, int turn, int choice) {
        Open open = OPEN.get(player);
        if (open == null || open.turn != turn) {
            return;
        }
        OPEN.remove(player);
        if (open.speaker().listensTo(player)) {
            open.speaker().listenTo(null);
        }
        if (choice == LEAVE) {
            return;
        }
        boolean near = open.one.isAlive() && open.one.level() == player.level() && player.isAlive()
            && open.speaker().hears(player);
        Page next = near && choice >= 0 && choice < open.page.replies().size()
            ? open.page.replies().get(choice).then().apply(player) : null;
        if (next == null) {
            WaterlineNetwork.show(player, TalkView.OVER);
        } else {
            open(player, open.one, next);
        }
    }
}

package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * La cargaison abandonnée : un navire marchand entier, sans personne à bord. On prend ses caisses, ou la barre et
 * tout le reste avec.
 */
final class Derelict {

    private Derelict() {}

    /** Le met à l'eau, au plus près de l'endroit promis. Faux s'il faut réessayer : la mer n'est pas encore chargée. */
    static boolean launch(ServerLevel level, SeaLedger ledger, Call call) {
        double heading = level.getRandom().nextInt(4) * Math.PI / 2;
        Commodity[] all = Commodity.values();
        int first = level.getRandom().nextInt(all.length);
        for (int[] shift : new int[][] {{0, 0}, {12, 0}, {-12, 0}, {0, 12}, {0, -12}, {12, 12}, {-12, -12}}) {
            Spot spot = new Spot(call.spot.x() + shift[0], call.spot.z() + shift[1]);
            Shipwright.Launched launched = Shipwright.launch(level, "mer/" + Voyager.Kind.MARCHAND.file,
                Voyager.Kind.MARCHAND.waterline, spot.x(), spot.z(), Shipwright.toward(heading), (places, dice) -> {
                    for (int i = 0; i < Math.min(places.size(), SeaSettings.CALL_CRATES.get()); i++) {
                        Shipwright.crate(level, places.get(i), all[(first + i % 2) % all.length]);
                    }
                }).orElse(null);
            if (launched != null) {
                Voyager one = new Voyager(launched.ship().getId(), Voyager.Kind.MARCHAND, call.name,
                    level.getGameTime(), spot.x(), spot.z());
                one.ended = level.getGameTime(); // personne à vaincre : il est à qui prend la barre
                ledger.launch(one);
                call.ship = one.ship;
                call.spot = spot;
                Waterline.LOGGER.info("appel : {} (navire {}) dérive en {}, {}", one.title(), one.ship, spot.x(), spot.z());
                return true;
            }
        }
        return false;
    }

    /** Vrai quand il est pris, coulé ou effacé. */
    static boolean gone(ServerLevel level, Call call) {
        Voyager one = SeaLedger.of(level.getServer()).voyager(call.ship).orElse(null);
        if (one == null || one.sunk) {
            return true;
        }
        if (!call.found) {
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator() && Voyages.under(player).filter(ship -> ship.getId() == call.ship).isPresent()) {
                    var at = Calls.at(player);
                    call.spot = new Spot((int) at.x, (int) at.z);
                    Calls.found(player, call, player.getGameProfile().getName() + " est monté à bord de « " + call.name
                        + " », abandonné.");
                    break;
                }
            }
        }
        return false;
    }
}

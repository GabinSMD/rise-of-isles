package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.sea.Shoal;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.Optional;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * La cargaison abandonnée : un navire marchand entier, sans personne à bord. On prend ses caisses, ou la barre et
 * tout le reste avec.
 */
final class Derelict implements Affair {

    static final Derelict CALL = new Derelict();

    private Derelict() {}

    @Override
    public String title() {
        return "Cargaison abandonnée";
    }

    @Override
    public String told(Call call) {
        return "« " + call.name + " » dérive sans équipage, la cale pleine.";
    }

    @Override
    public String clue(Call call) {
        return call.found ? "Trouvé ! On s'y presse déjà" : "Cherchez un navire sans personne à la barre";
    }

    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        return "« " + call.name + " » s'est perdu dans la brume, sa cargaison avec lui.";
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        return Calls.seek(level, world, (x, z) -> Shoal.drifts(world::sounding, x, z), dice)
            .map(spot -> new Call(SeaEvent.CARGAISON, Calls.name(dice), level.getGameTime(), spot,
                Rendezvous.around(spot, SeaSettings.CALL_RADIUS.get(), dice)));
    }

    /** Le met à l'eau, au plus près de l'endroit promis. Faux s'il faut réessayer : la mer n'est pas encore chargée. */
    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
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
    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        Voyager one = ledger.voyager(call.ship).orElse(null);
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

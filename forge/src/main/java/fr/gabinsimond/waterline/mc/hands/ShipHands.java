package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.DeckWalk.Cell;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/** Les marins d'un capitaine à bord de son navire : les faire monter, leur donner du travail, les payer. */
final class ShipHands {

    /** Un marin regarde ce qu'il a à faire quatre fois par seconde. */
    private static final int THINK = 5;
    /** Le navire se relit toutes les cinq secondes, ou dès qu'un marin y a changé quelque chose. */
    private static final int SURVEY = 100;
    /** Ce qui manque à bord se redit au plus toutes les deux minutes. */
    private static final int NAG = 2400;

    enum Fire {
        DEFENSE("On tire sur les pirates, et sur qui nous tire dessus."),
        VOLONTE("Feu à volonté sur tout navire étranger."),
        CESSEZ("Cessez le feu.");

        final String words;

        Fire(String words) {
            this.words = words;
        }
    }

    final UUID captain;
    final Map<UUID, Shipmate> bodies = new LinkedHashMap<>();
    final HelmWork helm = new HelmWork(this);
    final GunWork guns = new GunWork(this);
    final DeckWork chores = new DeckWork(this);
    private final Map<String, Long> said = new HashMap<>();

    ServerPlayer master;
    ServerLevel level;
    LoadedServerShip ship;
    ShipDeck deck;
    Fire fire = Fire.DEFENSE;
    private boolean stale;

    ShipHands(UUID captain) {
        this.captain = captain;
    }

    long now() {
        return level.getGameTime();
    }

    void redraw() {
        stale = true;
    }

    Optional<Shipmate> of(Duty duty) {
        return bodies.values().stream().filter(one -> one.hand().duty == duty).findFirst();
    }

    /** @param most combien peuvent travailler, les premiers engagés d'abord */
    void tick(ServerPlayer player, LoadedServerShip hull, HandsLedger.Company company, int most) {
        master = player;
        level = player.serverLevel();
        if (ship != null && ship.getId() != hull.getId()) {
            ashore();
        }
        ship = hull;
        if (deck == null || stale || now() - deck.drawn > SURVEY) {
            deck = ShipDeck.survey(level, ship);
            stale = false;
        }
        if (deck == null) {
            return;
        }
        if (now() % 10 == 0) {
            muster(company, most);
        }
        if (company.unpaid) {
            bodies.values().forEach(one -> one.doing = "attend sa solde");
            helm.letGo();
        } else {
            int turn = 0;
            for (Shipmate one : List.copyOf(bodies.values())) {
                if ((now() + turn++) % THINK == 0 && one.isAlive()
                        && (!one.attentive() || one.hand().duty == Duty.TIMONIER)) {
                    work(one);
                }
            }
            helm.tick();
        }
        if (now() % 20 == 0) {
            wages(company);
        }
    }

    private void work(Shipmate one) {
        if (chores.fight(one)) {
            one.task = null;
            one.doing = "se bat";
            return;
        }
        switch (one.hand().duty) {
            case TIMONIER -> helm.work(one);
            case GABIER -> chores.rig(one);
            case CANONNIER -> guns.work(one);
            case CHARPENTIER -> chores.mend(one);
            case SABREUR -> chores.guard(one);
        }
    }

    // ------------------------------------------------------------------ embarquer

    private void muster(HandsLedger.Company company, int most) {
        bodies.values().removeIf(body -> body.isRemoved() || !body.isAlive());
        List<Hand> called = company.hands.subList(0, Math.min(most, company.hands.size()));
        bodies.values().removeIf(body -> {
            boolean off = called.stream().noneMatch(hand -> hand.id.equals(body.hand().id));
            if (off) {
                leave(body);
            }
            return off;
        });
        for (Hand hand : called) {
            if (!bodies.containsKey(hand.id)) {
                Cell at = deck.footing(deck.helm != null ? deck.helm : deck.middle(), taken(null));
                Shipmate body = at == null ? null : Shipmate.board(level, deck, captain, hand, at);
                if (body != null) {
                    bodies.put(hand.id, body);
                }
                return; // un à la fois
            }
        }
    }

    private static void leave(Shipmate body) {
        if (body.getVehicle() != null) {
            body.getVehicle().discard();
        }
        body.discard();
    }

    /** Plus personne à bord : le capitaine est loin, parti, ou a changé de navire. */
    void ashore() {
        helm.letGo();
        bodies.values().forEach(ShipHands::leave);
        bodies.clear();
        deck = null;
    }

    /** Les cases où se tiennent les autres, capitaine compris. */
    List<Cell> taken(Shipmate but) {
        List<Cell> taken = new ArrayList<>(List.of(DeckWork.cell(deck, master)));
        bodies.values().stream().filter(one -> one != but && one.deck() != null).forEach(one -> taken.add(one.cell()));
        return taken;
    }

    // ------------------------------------------------------------------ payer

    private void wages(HandsLedger.Company company) {
        HandsLedger ledger = HandsLedger.of(level.getServer());
        int due = HandsSettings.WAGE.get() * company.hands.size();
        boolean atSea = !ship.isStatic() && !HavenGuard.docked(level, ship);
        if (atSea && !company.unpaid) {
            company.sailed += 20;
            ledger.setDirty();
        }
        if (company.sailed < HandsSettings.WAGE_MINUTES.get() * 1200) {
            return;
        }
        if (due == 0 || Goods.charge(master, due)) {
            company.sailed = 0;
            if (company.unpaid) {
                say("Merci, capitaine. On reprend le travail.");
            } else if (due > 0) {
                note("Solde de l'équipage : " + due + " doublons.");
            }
            company.unpaid = false;
        } else {
            if (!company.unpaid) {
                say("Et notre solde ? Sans " + due + " doublons, on ne touche plus à rien.");
            }
            company.unpaid = true;
        }
        ledger.setDirty();
    }

    // ------------------------------------------------------------------ parler

    /** Une ligne à l'encre grise, sans voix. */
    void note(String words) {
        master.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GRAY));
    }

    /** Le premier venu parle pour tous. */
    void say(String words) {
        bodies.values().stream().findFirst().ifPresent(one -> say(one, words));
    }

    void say(Shipmate one, String words) {
        master.sendSystemMessage(Component.literal(one.hand().name + " : ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
    }

    /** Ce qui manque, dit une fois puis tu un moment. */
    void lack(Shipmate one, String words) {
        long last = said.getOrDefault(words, -(long) NAG);
        if (now() - last >= NAG) {
            said.put(words, now());
            say(one, words);
        }
    }

    // ------------------------------------------------------------------ travailler

    /**
     * Un geste qui prend du temps. Changer d'avis en route le fait recommencer.
     *
     * @return vrai une fois, quand il est fini
     */
    boolean done(Shipmate one, Object task, int ticks) {
        if (!task.equals(one.task)) {
            one.task = task;
            one.busy = now() + ticks;
            one.swing(InteractionHand.MAIN_HAND);
            return false;
        }
        if (now() < one.busy) {
            if (now() % 15 < THINK) {
                one.swing(InteractionHand.MAIN_HAND);
            }
            return false;
        }
        one.task = null;
        return true;
    }

    /** Sans rien à faire, il reste près de là, et change de place de temps en temps. */
    void idle(Shipmate one, BlockPos home, String doing) {
        one.doing = doing;
        if (!"flâne".equals(one.task)) {
            Cell spot = deck.footing(home.offset(one.getRandom().nextInt(5) - 2, 0, one.getRandom().nextInt(5) - 2), taken(one));
            if (spot != null) {
                one.near(deck, spot, 0);
            }
            one.task = "flâne";
            one.busy = now() + 200 + one.getRandom().nextInt(500);
        } else if (now() > one.busy) {
            one.task = null;
        }
    }

    boolean underFire() {
        return Shipwrecks.underFire(ship.getId(), now());
    }
}

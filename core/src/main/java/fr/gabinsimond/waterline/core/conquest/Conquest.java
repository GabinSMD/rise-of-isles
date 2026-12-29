package fr.gabinsimond.waterline.core.conquest;

import fr.gabinsimond.waterline.core.conquest.News.Kind;
import fr.gabinsimond.waterline.core.conquest.Siege.Stage;
import fr.gabinsimond.waterline.core.season.Deed;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;

/**
 * Qui tient quelle île, qui la dispute, et quand tombe la couronne.
 *
 * <p>Une île libre se prend en hissant son pavillon. Une île tenue se prend en deux temps : un
 * blocus, qui annonce la bataille, puis la bataille elle-même, à une heure connue de tous. Personne
 * ne perd une île sans avoir eu une chance d'être là.
 *
 * <p>L'horloge est toujours donnée par l'appelant, en millisecondes. Comme dans
 * {@link fr.gabinsimond.waterline.core.crew.CrewRoster}, un geste rend vide s'il est fait, ou la
 * raison du refus, à montrer telle quelle.
 */
public final class Conquest {

    /** Sans navire assaillant pendant cinq minutes, le blocus est levé. */
    static final int BLOCKADE_PATIENCE = 5 * 60;

    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final long WEEK = 7 * DAY;
    /** On ne revient pas sur un assaut plus vieux que cela. */
    private static final long REMEMBERED = 30 * DAY;
    /** Ce qu'il reste de saison quand on prévient, du plus tôt au plus tard. */
    private static final long[] WARNINGS = {WEEK, DAY, Duration.ofHours(1).toMillis()};
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("H 'h' mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH);

    /**
     * @param since     depuis quand
     * @param collected jusqu'à quand la production a été touchée
     * @param truce     aucune attaque avant cette heure
     * @param delivered caisses reçues cette semaine
     */
    public record Hold(int crew, long since, long collected, long truce, int delivered) {

        Hold with(long collected, long truce, int delivered) {
            return new Hold(crew, since, collected, truce, delivered);
        }
    }

    /**
     * Une bataille passée ou en cours, de quoi la défaire si elle n'aurait pas dû compter.
     *
     * @param before ce que l'île était pour son tenant avant la bataille
     * @param end    zéro tant qu'on se bat
     * @param won    vrai si l'assaillant a pris l'île
     */
    public record Assault(String isle, int attacker, Hold before, long start, long end,
                          boolean won) {

        public boolean over() {
            return end != 0;
        }
    }

    /**
     * Un nom gravé : le roi d'une saison finie. Tout y est en toutes lettres, car l'équipage peut se
     * dissoudre et ses marins partir.
     *
     * @param id      le numéro de l'équipage, ou 0 pour un roi d'avant la 0.23.0
     * @param at      quand il a été couronné, ou 0
     * @param sailors ses marins ce soir-là, le capitaine d'abord
     */
    public record Crown(int season, String crew, int isles, int id, long at, List<String> sailors) {

        public Crown {
            sailors = List.copyOf(sailors);
        }
    }

    public record Rank(int crew, int isles) {}

    /**
     * Ce qu'un équipage vient de réussir sur une île.
     *
     * @param season la saison où cela compte : la dernière bataille finit juste avant la couronne
     */
    public record Feat(int crew, String isle, Deed deed, int season) {}

    private final Map<String, Isle> isles = new LinkedHashMap<>();
    private final Map<String, Hold> holds = new HashMap<>();
    private final Map<String, Siege> sieges = new HashMap<>();
    /** Le dernier assaut de chaque île. */
    private final Map<String, Assault> assaults = new HashMap<>();
    private final Map<Integer, Long> bountyPaid = new HashMap<>();
    private final List<Crown> crowns = new ArrayList<>();
    private final List<Feat> feats = new ArrayList<>();
    private final IntFunction<String> names;
    private final IntFunction<List<String>> sailors;
    private Rules rules = Rules.defaults();
    private int season = 1;
    private long seasonStart;
    private int week;
    private String law = "";
    private int lawWeek = -1;
    /** Combien des {@link #WARNINGS} ont été donnés cette saison. */
    private int warned;
    /** Entre deux saisons, l'heure où les îles se reprennent. Zéro le reste du temps. */
    private long opening;
    /** La dernière saison telle qu'elle était au couronnement, tant que la suivante n'a pas commencé. */
    private Memory closed;

    /**
     * @param names   le nom d'un équipage d'après son numéro
     * @param sailors les noms de ses marins, le capitaine d'abord
     */
    public Conquest(IntFunction<String> names, IntFunction<List<String>> sailors) {
        this.names = names;
        this.sailors = sailors;
    }

    public void rules(Rules rules) {
        this.rules = rules;
    }

    public Rules rules() {
        return rules;
    }

    // ------------------------------------------------------------------ îles

    /** Ajoute une île, ou la met à jour sans changer qui la tient. */
    public void declare(Isle isle) {
        isles.put(isle.id(), isle);
    }

    public void forget(String id) {
        isles.remove(id);
        holds.remove(id);
        sieges.remove(id);
        assaults.remove(id);
    }

    public Collection<Isle> isles() {
        return List.copyOf(isles.values());
    }

    public Optional<Isle> isle(String id) {
        return Optional.ofNullable(isles.get(id));
    }

    public Optional<Isle> watersAt(double x, double z) {
        return isles.values().stream().filter(i -> i.watersHold(x, z))
            .min(Comparator.comparingDouble(i -> Math.hypot(x - i.x(), z - i.z())));
    }

    /** L'île dont les eaux couvrent ce bloc, ou {@code null}. Appelé à chaque bloc changé : ni tri ni copie. */
    public Isle covering(int x, int z) {
        for (Isle isle : isles.values()) {
            if (isle.watersHold(x + 0.5, z + 0.5)) {
                return isle;
            }
        }
        return null;
    }

    public Optional<Hold> holdOf(String isle) {
        return Optional.ofNullable(holds.get(isle));
    }

    public Optional<Siege> siegeOf(String isle) {
        return Optional.ofNullable(sieges.get(isle));
    }

    public int held(int crew) {
        return (int) holds.values().stream().filter(h -> h.crew() == crew).count();
    }

    /** Du plus grand au plus petit. À égalité, le premier à y être arrivé passe devant. */
    public List<Rank> ranking() {
        Map<Integer, Long> reached = new HashMap<>();
        holds.values().forEach(h -> reached.merge(h.crew(), h.since(), Math::max));
        return reached.keySet().stream()
            .sorted(Comparator.<Integer>comparingInt(c -> -held(c))
                .thenComparing(reached::get).thenComparing(c -> c))
            .map(c -> new Rank(c, held(c))).toList();
    }

    /** Le premier du classement, s'il tient assez d'îles pour que les autres s'allient. */
    public Optional<Integer> feared() {
        return ranking().stream().findFirst().filter(r -> r.isles() >= rules.crownFrom())
            .map(Rank::crew);
    }

    // ------------------------------------------------------------------ protéger

    /** Vrai si cet équipage est chez lui sur l'île : elle est à lui, ou à personne. */
    public boolean atHome(String isle, int crew) {
        Hold hold = holds.get(isle);
        return hold == null || hold.crew() == crew;
    }

    /** Vrai pendant la bataille, et seulement là : un blocus ou un rendez-vous n'ouvrent rien. */
    public boolean embattled(String isle) {
        Siege siege = sieges.get(isle);
        return siege != null && siege.stage() == Stage.BATTLE;
    }

    /** Vrai si cet équipage prend part à la bataille en cours sur l'île, d'un côté ou de l'autre. */
    public boolean fights(String isle, int crew) {
        return embattled(isle) && (sieges.get(isle).side().contains(crew)
            || holds.containsKey(isle) && holds.get(isle).crew() == crew);
    }

    /** Vrai si ces deux équipages se disputent une île, du blocus à la bataille. */
    public boolean atWar(int one, int other) {
        return sieges.entrySet().stream().anyMatch(siege -> {
            Hold hold = holds.get(siege.getKey());
            var side = siege.getValue().side();
            return hold != null && (hold.crew() == one && side.contains(other)
                || hold.crew() == other && side.contains(one));
        });
    }

    public Optional<Assault> lastAssault(String isle) {
        return Optional.ofNullable(assaults.get(isle));
    }

    /**
     * Fait comme si le dernier assaut n'avait pas eu lieu : l'île revient à qui la tenait, avec une
     * trêve. Une bataille en cours s'arrête là. Les blocs ne sont pas l'affaire de cette classe.
     */
    public Optional<String> annul(String id, long now, List<News> news) {
        Assault assault = assaults.get(id);
        if (assault == null) {
            return Optional.of("Aucun assaut récent sur « " + title(id) + " ».");
        }
        if (!assault.over()) {
            sieges.remove(id);
            close(id, now, false);
        }
        Hold current = holds.get(id);
        // Prise depuis par d'autres, ou libérée en fin de saison : on n'y touche plus.
        boolean theirs = assault.won() && current != null && current.crew() == assault.attacker()
            && current.since() == assault.end();
        if (theirs) {
            sieges.remove(id);
            holds.put(id, assault.before());
        }
        Hold kept = holds.get(id);
        if (kept != null && kept.crew() == assault.before().crew()) {
            holds.put(id, kept.with(kept.collected(), truce(now), kept.delivered()));
        }
        assaults.put(id, new Assault(id, assault.attacker(), assault.before(), assault.start(),
            assaults.get(id).end(), false));
        news.add(new News(Kind.BATAILLE, "Assaut sur " + title(id) + " annulé"
            + (theirs ? " : l'île revient à " + names.apply(assault.before().crew()) : "") + ".",
            assault.before().crew()));
        return Optional.empty();
    }

    private void open(String isle, int attacker, Hold before, long now) {
        assaults.values().removeIf(a -> a.over() && now - a.end() > REMEMBERED);
        assaults.put(isle, new Assault(isle, attacker, before, now, 0, false));
    }

    private void close(String isle, long now, boolean won) {
        assaults.computeIfPresent(isle, (id, a) -> a.over() ? a
            : new Assault(id, a.attacker(), a.before(), a.start(), now, won));
    }

    /** Une bataille peut finir autrement que par les armes : équipage dissous, île perdue, saison close. */
    private void closeAbandoned(long now) {
        for (String isle : List.copyOf(assaults.keySet())) {
            if (!embattled(isle)) {
                close(isle, now, false);
            }
        }
    }

    // ------------------------------------------------------------------ prendre

    /** Hisser son pavillon au mât : prend une île libre, ou commence le blocus d'une île tenue. */
    public Optional<String> hoist(int crew, String id, Presence here, long now, List<News> news) {
        Isle isle = isles.get(id);
        if (isle == null) {
            return Optional.of("Cette île n'est pas à prendre.");
        }
        if (now < opening) {
            return Optional.of("La saison " + season + " s'ouvre " + when(opening, now) + ".");
        }
        if (seasonStart > 0 && now >= seasonEnd()) {
            return Optional.of("La saison se joue à la dernière bataille.");
        }
        Hold hold = holds.get(id);
        if (hold == null) {
            if (here.mast().keySet().stream().anyMatch(other -> other != crew)) {
                return Optional.of("Un autre équipage est au pied du mât.");
            }
            take(isle, crew, now, now);
            feats.add(new Feat(crew, id, Deed.ILE, season));
            news.add(new News(Kind.ILE_PRISE, isle.name() + " prise par "
                + names.apply(crew) + ".", crew));
            return Optional.empty();
        }
        if (hold.crew() == crew) {
            return Optional.of("Votre pavillon y flotte déjà.");
        }
        return blockade(crew, isle, hold, here, now, news);
    }

    private Optional<String> blockade(int crew, Isle isle, Hold hold, Presence here, long now,
                                      List<News> news) {
        Siege siege = sieges.get(isle.id());
        if (siege != null) {
            return siege.side().contains(crew)
                ? Optional.of("Vous y êtes déjà : tenez bon.") : join(crew, isle, hold, siege, news);
        }
        if (now < hold.truce()) {
            return Optional.of("Trêve sur " + isle.name() + " encore "
                + hours(hold.truce() - now) + ".");
        }
        if (tooLate(now + Duration.ofMinutes(rules.blockadeMinutes()).toMillis())) {
            return Optional.of("Trop tard pour un blocus : la saison finit "
                + when(seasonEnd(), now) + ".");
        }
        if (!here.online().contains(hold.crew())) {
            return Optional.of(names.apply(hold.crew())
                + " : personne en mer. On n'attaque pas des absents.");
        }
        if (here.ships().getOrDefault(crew, 0) == 0) {
            return Optional.of("Il faut un de vos navires dans les eaux de l'île.");
        }
        sieges.put(isle.id(), Siege.blockade(crew));
        news.add(new News(Kind.BLOCUS, "Blocus devant " + isle.name() + " : "
            + names.apply(crew) + " contre " + names.apply(hold.crew()) + ".", crew));
        return Optional.empty();
    }

    private Optional<String> join(int crew, Isle isle, Hold hold, Siege siege, List<News> news) {
        if (feared().filter(leader -> leader == hold.crew()).isEmpty()) {
            return Optional.of("Déjà attaquée. On ne s'allie que contre qui tient "
                + rules.crownFrom() + " îles.");
        }
        sieges.put(isle.id(), siege.joinedBy(crew));
        news.add(new News(Kind.BLOCUS, "Blocus devant " + isle.name() + " : "
            + names.apply(crew) + " en renfort.", crew));
        return Optional.empty();
    }

    private void take(Isle isle, int crew, long now, long truce) {
        holds.put(isle.id(), new Hold(crew, now, now, truce, 0));
        sieges.remove(isle.id());
        if (seasonStart == 0) {
            seasonStart = now; // la saison commence avec la première île prise
            closed = null;
        }
    }

    // ------------------------------------------------------------------ le temps qui passe

    /** À appeler une fois par seconde. */
    public List<News> tick(long now, Function<Isle, Presence> presence) {
        List<News> news = new ArrayList<>();
        if (opening > 0 && now >= opening) {
            opening = 0;
            news.add(new News(Kind.SAISON, "La saison " + season
                + " est ouverte : toutes les îles sont à prendre.", 0));
        }
        for (Isle isle : isles()) {
            Siege siege = sieges.get(isle.id());
            Hold hold = holds.get(isle.id());
            if (siege == null || hold == null) {
                continue;
            }
            Presence here = presence.apply(isle);
            switch (siege.stage()) {
                case BLOCKADE -> blockading(isle, hold, siege, here, now, news);
                case ANNOUNCED -> appointment(isle, hold, siege, here, now, news);
                case BATTLE -> fighting(isle, hold, siege, here, now, news);
            }
        }
        if (seasonStart > 0) {
            // La dernière semaine se compte au couronnement : rafler des îles vides juste avant ne sert à rien.
            int current = (int) Math.min(rules.seasonWeeks() - 1, (now - seasonStart) / WEEK);
            boolean settling = current > week;
            if (settling) {
                week = current;
                unpaid(news);
            }
            if (now < seasonEnd()) {
                warn(now, news);
            } else if (sieges.values().stream().noneMatch(s -> s.stage() == Stage.BATTLE)) {
                if (!settling) { // après une longue panne, on ne réclame pas deux semaines d'un coup
                    unpaid(news);
                }
                crown(now, news);
            }
        }
        closeAbandoned(now);
        return news;
    }

    private void blockading(Isle isle, Hold hold, Siege siege, Presence here, long now,
                            List<News> news) {
        int ours = here.ships(siege.side());
        int theirs = here.ships(Set.of(hold.crew()));
        if (ours == 0) {
            if (siege.idle() + 1 >= BLOCKADE_PATIENCE) {
                lift(isle, news, "Blocus levé devant " + isle.name() + ".", hold.crew());
            } else {
                sieges.put(isle.id(), siege.with(siege.progress(), siege.idle() + 1));
            }
            return;
        }
        // Un défenseur qui sort en force suffit à suspendre le blocus, jamais à l'annuler.
        boolean closed = ours > theirs && here.online().contains(hold.crew());
        int progress = siege.progress() + (closed ? 1 : 0);
        if (progress < rules.blockadeMinutes() * 60) {
            sieges.put(isle.id(), siege.with(progress, 0));
            return;
        }
        if (tooLate(now)) {
            lift(isle, news, "Blocus levé devant " + isle.name()
                + " : la saison finit avant la bataille.", hold.crew());
            return;
        }
        long battle = rules.nextBattle(now);
        sieges.put(isle.id(), siege.announced(battle, false));
        news.add(new News(Kind.BATAILLE, "Bataille pour " + isle.name() + " " + when(battle, now)
            + " : " + names.apply(siege.attacker()) + " contre " + names.apply(hold.crew()) + ".",
            siege.attacker(), battle));
    }

    private void appointment(Isle isle, Hold hold, Siege siege, Presence here, long now,
                             List<News> news) {
        if (now < siege.battleAt()) {
            return;
        }
        if (!here.online(siege.side())) {
            lift(isle, news, isle.name() + " : assaillants absents, défendue par "
                + names.apply(hold.crew()) + ".", hold.crew());
        } else if (here.online().contains(hold.crew())
                // Le dernier soir, pas de report : manquer le rendez-vous ne sauve pas une couronne.
                || !siege.delayed() && rules.dayAfter(siege.battleAt()) > seasonEnd()) {
            sieges.put(isle.id(), siege.battle(now));
            open(isle.id(), siege.attacker(), hold, now);
            news.add(new News(Kind.BATAILLE, "Bataille pour " + isle.name()
                + " : elle commence. Tenez le pied du mât !", siege.attacker()));
        } else if (!siege.delayed()) {
            long later = rules.dayAfter(siege.battleAt());
            sieges.put(isle.id(), siege.announced(later, true));
            news.add(new News(Kind.BATAILLE, "Bataille pour " + isle.name()
                + " remise " + when(later, now) + " : défenseurs absents. Pas d'autre report.", hold.crew(),
                later));
        } else {
            win(isle, hold, siege, now, news);
        }
    }

    private void fighting(Isle isle, Hold hold, Siege siege, Presence here, long now,
                          List<News> news) {
        Set<Integer> defenders = Set.of(hold.crew());
        int ours = here.ships(siege.side());
        int theirs = here.ships(defenders);
        // Autant de navires par camp : celui qui en amène trop ne compte plus au pied du mât.
        boolean attack = here.mast(siege.side()) > 0 && ours <= Math.max(1, theirs);
        boolean defend = here.mast(defenders) > 0 && theirs <= Math.max(1, ours);
        int progress = attack && !defend ? siege.progress() + 1
            : attack ? siege.progress() : Math.max(0, siege.progress() - 1);
        if (progress >= rules.holdSeconds()) {
            win(isle, hold, siege, now, news);
        } else if (now >= siege.battleAt() + Duration.ofMinutes(rules.battleMinutes()).toMillis()) {
            holds.put(isle.id(), hold.with(hold.collected(), truce(now), hold.delivered()));
            feats.add(new Feat(hold.crew(), isle.id(), Deed.DEFENSE, season));
            lift(isle, news, isle.name() + " défendue par " + names.apply(hold.crew()) + ".",
                hold.crew());
        } else {
            sieges.put(isle.id(), siege.with(progress, 0));
        }
    }

    private void win(Isle isle, Hold hold, Siege siege, long now, List<News> news) {
        if (siege.stage() != Stage.BATTLE) {
            open(isle.id(), siege.attacker(), hold, now); // gagnée sans combat, mais contestable aussi
        }
        Deed deed = siege.stage() == Stage.BATTLE ? Deed.BATAILLE : Deed.ILE;
        siege.side().forEach(crew -> feats.add(new Feat(crew, isle.id(), deed, season)));
        close(isle.id(), now, true);
        take(isle, siege.attacker(), now, truce(now));
        news.add(new News(Kind.ILE_PRISE, isle.name() + " prise par "
            + names.apply(siege.attacker()) + ", perdue par " + names.apply(hold.crew()) + ".", siege.attacker()));
    }

    /** Ce que des équipages ont réussi depuis le dernier appel. */
    public List<Feat> feats() {
        List<Feat> done = List.copyOf(feats);
        feats.clear();
        return done;
    }

    private void lift(Isle isle, List<News> news, String text, int crew) {
        sieges.remove(isle.id());
        news.add(new News(Kind.BATAILLE, text, crew));
    }

    /** Commence tout de suite une bataille annoncée ou un blocus : pour l'essai et les événements. */
    public boolean hasten(String isle, long now) {
        Siege siege = sieges.get(isle);
        if (siege == null || siege.stage() == Stage.BATTLE) {
            return false;
        }
        sieges.put(isle, siege.announced(now, false));
        return true;
    }

    private long truce(long now) {
        return now + Duration.ofHours(rules.truceHours()).toMillis();
    }

    // ------------------------------------------------------------------ entretien et production

    /** Les îles d'un équipage, de la plus anciennement tenue à la dernière prise. */
    private List<String> holdings(int crew) {
        return holds.entrySet().stream().filter(e -> e.getValue().crew() == crew)
            .sorted(Comparator.<Map.Entry<String, Hold>>comparingLong(e -> e.getValue().since())
                .thenComparing(Map.Entry::getKey))
            .map(Map.Entry::getKey).toList();
    }

    /**
     * Caisses que cette île attend encore cette semaine. Les premières tenues n'attendent rien ;
     * chacune des suivantes coûte plus que la précédente, et se ravitaille sur place : dans une mer
     * sans fin, c'est ce qui borne un empire.
     */
    public int owed(String isle) {
        Hold hold = holds.get(isle);
        return hold == null ? 0 : owed(holdings(hold.crew()), isle);
    }

    private int owed(List<String> holdings, String isle) {
        int extra = holdings.indexOf(isle) - rules.freeIsles();
        return extra < 0 ? 0 : Math.max(0, rules.cratesPerIsle() + extra * rules.cratesMore()
            - holds.get(isle).delivered());
    }

    /** Le total que cet équipage doit encore livrer cette semaine. */
    public int owed(int crew) {
        List<String> holdings = holdings(crew);
        return holdings.stream().mapToInt(isle -> owed(holdings, isle)).sum();
    }

    public void deliver(String isle, int crates) {
        holds.computeIfPresent(isle,
            (id, h) -> h.with(h.collected(), h.truce(), h.delivered() + crates));
    }

    /** Doublons à prendre au mât. Une île d'absents en garde quelques jours, pas davantage. */
    public int yieldOf(String isle, long now) {
        Hold hold = holds.get(isle);
        if (hold == null) {
            return 0;
        }
        double days = Math.min(rules.yieldDays(), (now - hold.collected()) / (double) DAY);
        return (int) (Math.max(0, days) * rules.dailyYield());
    }

    public int collect(String isle, long now) {
        int yield = yieldOf(isle, now);
        if (yield > 0) {
            Hold h = holds.get(isle);
            holds.put(isle, h.with(now, h.truce(), h.delivered()));
        }
        return yield;
    }

    /** Fin de semaine : toute île en plus qui n'a pas reçu son compte redevient libre. */
    private void unpaid(List<News> news) {
        for (Rank rank : ranking()) {
            List<String> holdings = holdings(rank.crew());
            List<String> lost = holdings.stream().filter(id -> owed(holdings, id) > 0).toList();
            if (lost.isEmpty()) {
                continue;
            }
            // Une seule nouvelle, même pour vingt îles : personne ne lirait vingt lignes.
            String which = lost.size() == 1 ? title(lost.get(0)) + ", mal ravitaillée, perdue"
                : lost.size() <= 4 ? String.join(", ", lost.stream().map(this::title).toList())
                    + ", mal ravitaillées, perdues"
                : lost.size() + " îles mal ravitaillées, perdues";
            lost.forEach(id -> {
                holds.remove(id);
                sieges.remove(id);
            });
            news.add(new News(Kind.ILE_PERDUE, which + " par " + names.apply(rank.crew()) + ".",
                rank.crew()));
        }
        holds.replaceAll((id, h) -> h.with(h.collected(), h.truce(), 0));
    }

    /**
     * La prime d'un navire coulé à l'équipage le plus craint, une fois par jour.
     *
     * @return zéro si ce navire ne vaut rien ce soir
     */
    public int bounty(int sunk, long now) {
        if (feared().filter(leader -> leader == sunk).isEmpty()
                || now - bountyPaid.getOrDefault(sunk, Long.MIN_VALUE / 2) < DAY) {
            return 0;
        }
        bountyPaid.put(sunk, now);
        return bountyOn(sunk);
    }

    public int bountyOn(int crew) {
        return feared().filter(leader -> leader == crew).isEmpty() ? 0
            : (held(crew) - rules.crownFrom() + 1) * rules.bounty();
    }

    // ------------------------------------------------------------------ saison et couronne

    public int season() {
        return season;
    }

    /** Zéro tant que personne n'a pris d'île. */
    public long seasonStart() {
        return seasonStart;
    }

    /** De 1 au nombre de semaines de la saison. */
    public int weekOf(long now) {
        return seasonStart == 0 ? 1
            : (int) Math.min(rules.seasonWeeks(), (now - seasonStart) / WEEK + 1);
    }

    /** Le premier soir de bataille une fois les semaines écoulées, ou zéro si rien n'a commencé. */
    public long seasonEnd() {
        return seasonStart == 0 ? 0 : rules.evening(seasonStart + rules.seasonWeeks() * WEEK);
    }

    /** Zéro, sauf entre deux saisons. */
    public long opening() {
        return opening;
    }

    /** Vrai si un blocus fini à cette heure n'aurait plus sa bataille avant la couronne. */
    private boolean tooLate(long at) {
        return rules.nextBattle(at) > seasonEnd();
    }

    private void warn(long now, List<News> news) {
        long end = seasonEnd();
        int due = 0;
        while (due < WARNINGS.length && end - now <= WARNINGS[due]) {
            due++;
        }
        if (due > warned) {
            String text = "La saison " + season + " finit " + when(end, now) + ".";
            if (due == 2) {
                text += " Ensuite les îles se libèrent : videz vos coffres, touchez votre production.";
            } else if (due == 3) {
                text += ranking().stream().findFirst().map(first -> " En tête : "
                    + names.apply(first.crew()) + ", " + count(first.isles()) + ".").orElse("");
            }
            news.add(new News(Kind.SAISON, text, 0, due == 2 ? end : 0));
        }
        warned = due; // une saison rallongée préviendra de nouveau
    }

    private static String count(int isles) {
        return isles + (isles > 1 ? " îles" : " île");
    }

    public List<Crown> crowns() {
        return List.copyOf(crowns);
    }

    /**
     * Le premier est couronné, son nom gravé, et toutes les îles redeviennent libres. Rien d'autre ne
     * s'efface : équipages, navires, doublons et bâtiments passent d'une saison à l'autre.
     */
    public void crown(long now, List<News> news) {
        Memory before = remember();
        opening = rules.restHours() == 0 ? 0 : now + Duration.ofHours(rules.restHours()).toMillis();
        String free = opening == 0 ? "Toutes les îles sont de nouveau libres."
            : "Les îles se libèrent, et se reprendront " + when(opening, now) + ".";
        ranking().stream().findFirst().ifPresentOrElse(king -> {
            crowns.add(new Crown(season, names.apply(king.crew()), king.isles(), king.crew(), now,
                sailors.apply(king.crew())));
            news.add(new News(Kind.COURONNE, "Couronne de la saison " + season + " : "
                + names.apply(king.crew()) + ", avec " + count(king.isles()) + ". " + free, king.crew()));
        }, () -> news.add(new News(Kind.COURONNE, "La saison " + season
            + " finit sans roi. " + free, 0)));
        season++;
        seasonStart = 0;
        week = 0;
        warned = 0;
        holds.clear();
        sieges.clear();
        closeAbandoned(now);
        bountyPaid.clear();
        law = "";
        lawWeek = -1;
        closed = before;
    }

    /** Reprend la saison qu'un couronnement vient de clore, pavillons compris. */
    public Optional<String> uncrown(long now, List<News> news) {
        if (closed == null) {
            return Optional.of("Aucun couronnement à défaire : la nouvelle saison a commencé, ou rien n'a fini.");
        }
        if (closed.seasonStart() > 0
                && now >= rules.evening(closed.seasonStart() + rules.seasonWeeks() * WEEK)) {
            return Optional.of("La saison " + closed.season() + " est allée à son terme. Pour la "
                + "prolonger, augmentez d'abord semainesParSaison.");
        }
        restore(closed);
        closed = null;
        news.add(new News(Kind.SAISON, "Couronnement annulé : la saison " + season + " reprend.", 0));
        return Optional.empty();
    }

    /** La loi du meneur : une phrase par semaine, que tout le monde lit et que personne n'applique. */
    public Optional<String> proclaim(int crew, String text, long now, List<News> news) {
        if (ranking().stream().findFirst().filter(r -> r.crew() == crew).isEmpty()) {
            return Optional.of("Seul l'équipage qui tient le plus d'îles fait la loi.");
        }
        int thisWeek = weekOf(now);
        if (lawWeek == thisWeek) {
            return Optional.of("Une loi par semaine : « " + law + " » tient encore.");
        }
        String clean = text.strip();
        if (clean.isEmpty() || clean.length() > 80) {
            return Optional.of("Une loi tient en 80 lettres.");
        }
        law = clean;
        lawWeek = thisWeek;
        news.add(new News(Kind.LOI, "Loi de la semaine, par " + names.apply(crew) + " : « "
            + clean + " »", crew));
        return Optional.empty();
    }

    public String law() {
        return law;
    }

    /** Un équipage dissous rend ses îles. */
    public boolean retainCrews(Set<Integer> alive) {
        boolean changed = holds.values().removeIf(h -> !alive.contains(h.crew()));
        changed |= sieges.entrySet().removeIf(e -> !alive.contains(e.getValue().attacker())
            || !holds.containsKey(e.getKey()));
        return changed;
    }

    // ------------------------------------------------------------------ sauvegarde

    /** Tout l'état, pour l'écrire et le relire. Les îles et les règles n'en font pas partie. */
    public record Memory(Map<String, Hold> holds, Map<String, Siege> sieges,
                         List<Assault> assaults,
                         Map<Integer, Long> bountyPaid,
                         List<Crown> crowns, int season, long seasonStart, int week,
                         String law, int lawWeek, int warned, long opening) {}

    public Memory remember() {
        return new Memory(Map.copyOf(holds), Map.copyOf(sieges),
            List.copyOf(assaults.values()),
            Map.copyOf(bountyPaid), List.copyOf(crowns), season, seasonStart, week, law, lawWeek,
            warned, opening);
    }

    /** La saison à rendre si le couronnement était une erreur, ou {@code null}. */
    public Memory closed() {
        return closed;
    }

    public void restore(Memory memory, Memory closed) {
        restore(memory);
        this.closed = closed;
    }

    public void restore(Memory memory) {
        holds.clear();
        sieges.clear();
        assaults.clear();
        bountyPaid.clear();
        crowns.clear();
        holds.putAll(memory.holds());
        sieges.putAll(memory.sieges());
        memory.assaults().forEach(a -> assaults.put(a.isle(), a));
        bountyPaid.putAll(memory.bountyPaid());
        crowns.addAll(memory.crowns());
        season = Math.max(1, memory.season());
        seasonStart = memory.seasonStart();
        week = memory.week();
        law = memory.law();
        lawWeek = memory.lawWeek();
        warned = memory.warned();
        opening = memory.opening();
    }

    // ------------------------------------------------------------------ dire

    /** « aujourd'hui à 21 h 00 », « demain à 21 h 00 », ou « le 6 mars à 21 h 00 ». */
    public String when(long at, long now) {
        var then = Instant.ofEpochMilli(at).atZone(rules.zone());
        var today = Instant.ofEpochMilli(now).atZone(rules.zone()).toLocalDate();
        String day = then.toLocalDate().equals(today) ? "aujourd'hui"
            : then.toLocalDate().equals(today.plusDays(1)) ? "demain" : "le " + DATE.format(then);
        return day + " à " + HOUR.format(then);
    }

    /** Une île que la carte ne connaît plus garde au moins son identifiant. */
    private String title(String id) {
        return isle(id).map(Isle::name).orElse(id);
    }

    private static String hours(long millis) {
        long hours = (millis + Duration.ofHours(1).toMillis() - 1) / Duration.ofHours(1).toMillis();
        return hours + (hours > 1 ? " heures" : " heure");
    }
}

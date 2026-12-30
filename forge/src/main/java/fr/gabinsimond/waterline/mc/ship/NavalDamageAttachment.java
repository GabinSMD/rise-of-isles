package fr.gabinsimond.waterline.mc.ship;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.BuoyancySolver;
import fr.gabinsimond.waterline.core.BuoyantForce;
import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.FloodConfig;
import fr.gabinsimond.waterline.core.FloodModel;
import fr.gabinsimond.waterline.core.FloodReconciler;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.Hydrodynamics;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.core.RescanGate;
import fr.gabinsimond.waterline.core.SeaPlane;
import fr.gabinsimond.waterline.core.WaterLedger;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBi;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

/**
 * Le seul pont entre Valkyrien Skies et {@code naval-core}.
 *
 * <p>Trois threads se croisent ici, et un seul mécanisme les sépare : chaque donnée
 * traversant une frontière est une référence {@code volatile} vers un objet immuable.
 *
 * <ul>
 *   <li>Le <b>thread serveur</b> écrit {@code seaPlane} et lit {@code waterSnapshot} ;
 *   <li>le <b>thread worker</b> écrit {@code model} ;
 *   <li>le <b>thread physique</b> lit les deux, possède {@code water}, et publie
 *       {@code waterSnapshot}.
 * </ul>
 *
 * <p>{@code physTick} ne touche jamais au monde Minecraft — c'est la contrainte §8.2 de la
 * spec, et la violer produit des plantages qui n'arrivent qu'en multijoueur chargé.
 */
public final class NavalDamageAttachment implements ShipPhysicsListener {

    private static final double WATER_DENSITY = 1000.0;
    private static final double GRAVITY = 9.81;

    /** Pas de temps de repli quand VS2 appelle la surcharge sans {@code dt}. */
    private static final double FALLBACK_DT = 1.0 / 60.0;

    @JsonIgnore private volatile HullModel model;
    @JsonIgnore private volatile Plane seaPlane;
    @JsonIgnore private volatile Bow bow = Bow.NORTH;
    @JsonIgnore private volatile double[] waterSnapshot = new double[0];
    @JsonIgnore private final RescanGate gate = new RescanGate(10);

    /** Eau restaurée depuis la sauvegarde, en attente du premier modèle. */
    @JsonIgnore private volatile List<WaterLedger.Entry> pendingWater = List.of();

    /**
     * Dernier bilan des forces, pour {@code /naval debug}.
     *
     * <p>Trois nombres bruts plutôt qu'une chaîne : le thread physique passe soixante fois par
     * seconde et n'a aucune raison d'y formater du texte. La mise en forme appartient à la
     * commande, qui ne s'exécute que lorsqu'on la tape.
     */
    @JsonIgnore private volatile int forceCount = -1;
    @JsonIgnore private volatile double forceTotal;
    @JsonIgnore private volatile double buoyancyOffsetX;
    @JsonIgnore private volatile double buoyancyOffsetZ;
    @JsonIgnore private volatile double submergedVolume;
    @JsonIgnore private volatile double shipWeightNewtons;
    @JsonIgnore private volatile double liftNewtons;
    @JsonIgnore private volatile double embarkedWaterNewtons;

    /** Bilan lisible : poussée totale et écart du centre de carène à l'axe de la coque. */
    @JsonIgnore
    public String forceTrace() {
        if (forceCount < 0) {
            return "aucun tick physique";
        }
        if (forceCount == 0) {
            return "solveur muet : aucune force";
        }
        // Portance et poids de l'eau séparés : leur somme seule ne dit pas si un navire tient
        // parce qu'il est peu percé ou parce qu'il a de la réserve. La marge, elle, le dit.
        return String.format(
            "%d force(s) · portance %.0f N sur %.0f m³ immergés · eau embarquée %.1f t "
                + "(%.0f N) · marge %+.0f N · centre de carène %+.2f m (travers) %+.2f m (long)",
            forceCount, liftNewtons, submergedVolume,
            embarkedWaterNewtons / 9810.0, embarkedWaterNewtons,
            liftNewtons - shipWeightNewtons, // la masse contient déjà l'eau
            buoyancyOffsetX, buoyancyOffsetZ);
    }

    /** Coups de pompe demandés par le thread serveur, donnés par le thread physique. */
    @JsonIgnore private final Queue<Stroke> strokes = new ConcurrentLinkedQueue<>();

    /** @param hold rang de la cale dans {@code model}, le seul où ce rang ait un sens */
    private record Stroke(HullModel model, int hold, double volume) {}

    /**
     * L'eau qu'aucun bloc ne porte : une cellule prise par une caisse ou un coffre ne se peint pas. Sans son poids, un
     * marchand chargé à ras bord ne coulerait jamais.
     */
    private record Unseen(double tonnes, double x, double y, double z) {}

    @JsonIgnore private volatile Unseen unseen = new Unseen(0, 0, 0, 0);

    /** @param cells nombre de ces cellules, d'une tonne chacune ; puis leur centre */
    public void acceptUnseen(int cells, double x, double y, double z) {
        unseen = new Unseen(cells, x, y, z);
    }

    /** Propriété exclusive du thread physique — jamais lue ailleurs. */
    @JsonIgnore private double[] water = new double[0];
    @JsonIgnore private long appliedGeneration = -1;
    @JsonIgnore private HullModel previousModel;

    /** Vrai quand notre poussée et notre frottement remplacent ceux de Valkyrien Skies. */
    @JsonIgnore private boolean carriesHull;

    /** Le sens de l'étrave, relu avec le gréement : l'eau freine peu de l'avant, beaucoup de travers. */
    public void acceptBow(Bow newBow) {
        this.bow = newBow;
    }

    // ---------------------------------------------------------------- thread worker

    public void acceptModel(HullModel newModel) {
        this.model = newModel;
    }

    // ---------------------------------------------------------------- thread serveur

    /** Trace du dernier appel, pour que /naval debug puisse dire pourquoi le plan est absent. */
    @JsonIgnore private volatile String seaPlaneTrace = "jamais appelé";

    @JsonIgnore
    public String seaPlaneTrace() {
        return seaPlaneTrace;
    }

    public void setSeaPlaneRow(double m10, double m11, double m12, double m13, double waterY) {
        if (Double.isNaN(waterY) || Double.isInfinite(waterY)) {
            this.seaPlane = null; // navire hors de l'eau : aucune force de compartiment
            this.seaPlaneTrace = "waterY non fini";
            return;
        }
        try {
            this.seaPlane = SeaPlane.fromShipToWorld(m10, m11, m12, m13, waterY);
            this.seaPlaneTrace = String.format(
                "posé n=(%.2f,%.2f,%.2f) d=%.2f", m10, m11, m12, m13 - waterY);
        } catch (IllegalArgumentException e) {
            this.seaPlane = null; // navire sans orientation exploitable
            this.seaPlaneTrace = "refusé : " + e.getMessage();
        }
    }

    /** Boîte du dernier passage. Thread serveur uniquement. */
    @JsonIgnore private AABBi lastBox;

    /** Vrai si la boîte du navire n'est plus celle du passage précédent. */
    public boolean boxChanged(AABBic box) {
        AABBi now = box == null ? lastBox : new AABBi(box);
        boolean changed = now != null && !now.equals(lastBox);
        lastBox = now;
        return changed;
    }

    @JsonIgnore
    public RescanGate gate() {
        return gate;
    }

    @JsonIgnore
    public HullModel model() {
        return model;
    }

    /** Le plan d'eau publié par le tick serveur, ou {@code null} si le navire n'est pas à flot. */
    @JsonIgnore
    public Plane seaPlane() {
        return seaPlane;
    }

    @JsonIgnore
    public double[] waterSnapshot() {
        return waterSnapshot.clone();
    }

    /**
     * Retire de l'eau de la cale où trempe le tuyau, posé en {@code (x, y, z)}.
     *
     * @param hose longueur du tuyau sous la pompe, en blocs
     * @return l'eau qui reste, ou NaN s'il n'y a pas de cale là-dessous
     */
    public double pump(int x, int y, int z, int hose, double volume) {
        HullModel current = model;
        double[] filled = waterSnapshot;
        if (current == null || filled.length != current.compartments().size()) {
            return Double.NaN;
        }
        for (int depth = 1; depth <= hose; depth++) {
            int cell = current.grid().index(x, y - depth, z);
            for (int i = 0; cell >= 0 && i < filled.length; i++) {
                for (int voxel : current.compartments().get(i).voxels()) {
                    if (voxel == cell) {
                        strokes.add(new Stroke(current, i, volume));
                        return Math.max(0.0, filled[i] - volume);
                    }
                }
            }
        }
        return Double.NaN;
    }

    public void restoreWater(List<WaterLedger.Entry> entries) {
        this.pendingWater = List.copyOf(entries);
        this.appliedGeneration = -1; // force la réapplication au prochain physTick
    }

    /**
     * Forme persistée : l'eau, et seulement l'eau.
     *
     * <p>Tout le reste — grille, compartiments, plan d'eau — se recalcule en une fraction de
     * seconde au chargement. Le sauvegarder reviendrait à figer une géométrie qui a peut-être
     * changé pendant que le monde était fermé.
     *
     * <p>Valkyrien Skies n'écrit que les champs, jamais les accesseurs : sans
     * {@code @JsonProperty}, rien n'était sauvegardé et les cales se vidaient à chaque redémarrage.
     *
     * @return quatre nombres par cale : point bas x, y, z, puis volume
     */
    @JsonProperty("storedWater")
    public double[] getStoredWater() {
        List<WaterLedger.Entry> entries = embarked();
        double[] flat = new double[entries.size() * 4];
        for (int i = 0; i < entries.size(); i++) {
            WaterLedger.Entry entry = entries.get(i);
            flat[4 * i] = entry.sumpX();
            flat[4 * i + 1] = entry.sumpY();
            flat[4 * i + 2] = entry.sumpZ();
            flat[4 * i + 3] = entry.volume();
        }
        return flat;
    }

    private List<WaterLedger.Entry> embarked() {
        HullModel snap = model;
        double[] w = waterSnapshot;
        if (snap != null && w.length == snap.compartments().size()) {
            return WaterLedger.capture(snap.compartments(), w);
        }
        return pendingWater; // rien de calculé encore : on repropose ce qu'on avait reçu
    }

    @JsonProperty("storedWater")
    public void setStoredWater(double[] flat) {
        List<WaterLedger.Entry> entries = new ArrayList<>();
        for (int i = 0; flat != null && i + 3 < flat.length; i += 4) {
            entries.add(new WaterLedger.Entry(
                (int) flat[i], (int) flat[i + 1], (int) flat[i + 2], flat[i + 3]));
        }
        restoreWater(entries);
    }

    // ---------------------------------------------------------------- thread physique

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel) {
        step(physShip, FALLBACK_DT);
    }

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel, double dt) {
        step(physShip, dt > 0 ? dt : FALLBACK_DT);
    }

    private void step(PhysShip physShip, double dt) {
        HullModel current = model;
        Plane sea = seaPlane;
        boolean ours = current != null && sea != null;
        if (ours != carriesHull) {
            // Valkyrien Skies porte aussi la coque, de plus de la moitié de son poids (mesuré :
            // 1 069 kN sur 1 726). Les deux poussées s'ajoutaient, le navire flottait un mètre
            // trop haut, et une brèche ouverte à fond de cale restait au sec. Une seule des deux
            // compte : la nôtre dès qu'elle est connue, la sienne sinon.
            physShip.setBuoyantFactor(ours ? 0.0 : 1.0);
            // Même raison pour le frottement de l'eau : le sien freine autant de face que de
            // travers, le nôtre est dans Hydrodynamics. Il lui reste un frein qu'aucun réglage ne
            // coupe, voir Propulsion.DEFAULT_THRUST_PER_M2.
            physShip.setDoFluidDrag(!ours);
            carriesHull = ours;
        }
        if (!ours) {
            return; // pas encore de géométrie, ou navire hors de l'eau : dégradation propre
        }

        adoptGeometry(current, sea);

        List<Compartment> comps = current.compartments();
        HullGrid grid = current.grid();
        FloodConfig cfg = ShipSettings.tuning().flood();

        for (int i = 0; i < comps.size(); i++) {
            water[i] = FloodModel.tick(grid, comps.get(i), sea, water[i], dt, cfg);
        }
        for (Stroke s = strokes.poll(); s != null; s = strokes.poll()) {
            if (s.model() == current) { // la coque a changé entre-temps : ce coup est perdu
                water[s.hold()] = Math.max(0.0,
                    water[s.hold()] - FloodModel.stroke(s.volume(), comps.get(s.hold()), sea, cfg));
            }
        }
        waterSnapshot = water.clone();

        // Bilan tenu au passage : sans lui, une gîte qui ne vient pas ne dit pas si le solveur
        // rend zéro ou si le navire est simplement posé sur le fond. Les deux se corrigent
        // très différemment.
        int count = 0;
        double total = 0.0;
        double lift = 0.0;
        double embarked = 0.0;
        double momentX = 0.0;
        double momentZ = 0.0;
        for (BuoyantForce f :
                BuoyancySolver.solve(grid, comps, water, sea, WATER_DENSITY, GRAVITY)) {
            if (f.magnitude() < 0.0) {
                // Le poids de l'eau embarquée n'est pas appliqué ici : Valkyrien Skies donne déjà
                // une tonne à chaque bloc de bilge_water posé dans la cale (mesuré). L'ajouter le
                // compterait deux fois. Passer par les blocs donne en prime l'inertie : un navire
                // qui embarque de l'eau accélère moins.
                embarked -= f.magnitude();
                continue;
            }
            physShip.applyWorldForceToModelPos(
                new Vector3d(0, f.magnitude(), 0),
                new Vector3d(f.pointX(), f.pointY(), f.pointZ()));
            count++;
            total += f.magnitude();
            lift += f.magnitude();
            momentX += f.magnitude() * f.pointX();
            momentZ += f.magnitude() * f.pointZ();
        }
        Unseen hidden = unseen;
        if (hidden.tonnes() > 0) {
            physShip.applyWorldForceToModelPos(new Vector3d(0, -hidden.tonnes() * 1000 * GRAVITY, 0),
                new Vector3d(hidden.x(), hidden.y(), hidden.z()));
        }
        // Amortissement. La poussée seule fait de la carène un ressort parfait : elle rappelle
        // le navire vers son tirant d'eau d'équilibre, rien ne dissipe l'énergie, et il rebondit
        // sans fin. L'eau, elle, freine — d'autant plus que la coque y est enfoncée.
        double submergedVolume = lift / (WATER_DENSITY * GRAVITY);
        double heave = Hydrodynamics.heaveDamping(submergedVolume,
            physShip.getVelocity().y(), WATER_DENSITY, Hydrodynamics.HEAVE_DAMPING);
        if (heave != 0.0) {
            // Au centre de masse : une force appliquée ailleurs ajouterait un couple parasite.
            physShip.applyWorldForceToModelPos(
                new Vector3d(0.0, heave, 0.0), new Vector3d(physShip.getCenterOfMass()));
        }

        Vector3d forward = RigAttachment.worldForward(physShip, bow);
        double level = Math.hypot(forward.x, forward.z);
        if (level > 1e-3) { // debout sur l'étrave, un navire n'a plus d'avant
            double[] resistance = Hydrodynamics.resistance(
                physShip.getVelocity().x(), physShip.getVelocity().z(),
                forward.x / level, forward.z / level,
                submergedVolume, bow.length(grid.sizeX(), grid.sizeZ()), WATER_DENSITY);
            physShip.applyWorldForceToModelPos(
                new Vector3d(resistance[0], 0.0, resistance[1]),
                new Vector3d(physShip.getCenterOfMass()));
        }

        double gyration = Hydrodynamics.gyrationRadius(
            grid.sizeX(), grid.sizeY(), grid.sizeZ());
        Vector3dc omega = physShip.getOmega();
        physShip.applyWorldTorque(new Vector3d(
            Hydrodynamics.angularDamping(submergedVolume, omega.x(), gyration,
                WATER_DENSITY, Hydrodynamics.ANGULAR_DAMPING),
            Hydrodynamics.angularDamping(submergedVolume, omega.y(), gyration,
                WATER_DENSITY, Hydrodynamics.ANGULAR_DAMPING),
            Hydrodynamics.angularDamping(submergedVolume, omega.z(), gyration,
                WATER_DENSITY, Hydrodynamics.ANGULAR_DAMPING)));

        // L'écart se mesure au centre de la coque : une abscisse absolue de plusieurs millions
        // ne dit rien à l'œil, alors qu'un décalage en mètres se lit d'un coup.
        double hullMidX = grid.originX() + (grid.sizeX() - 1) / 2.0;
        double hullMidZ = grid.originZ() + (grid.sizeZ() - 1) / 2.0;
        forceCount = count;
        forceTotal = total;
        this.submergedVolume = submergedVolume;
        this.liftNewtons = lift;
        this.embarkedWaterNewtons = embarked;
        this.shipWeightNewtons = physShip.getMass() * GRAVITY;
        buoyancyOffsetX = total == 0 ? 0 : momentX / total - hullMidX;
        buoyancyOffsetZ = total == 0 ? 0 : momentZ / total - hullMidZ;
    }

    /**
     * Aligne l'eau embarquée sur la géométrie courante.
     *
     * <p>Le worker peut publier une géométrie toute neuve entre deux ticks physiques : une
     * cloison détruite, un bloc reposé, ou simplement la première résolution après un
     * chargement. L'eau ne se reporte jamais par index — elle se reverse cellule par cellule.
     */
    private void adoptGeometry(HullModel current, Plane sea) {
        if (current.generation() == appliedGeneration) {
            return;
        }

        List<WaterLedger.Entry> pending = pendingWater;
        if (!pending.isEmpty()) {
            // Reprise de sauvegarde : l'eau retrouve son compartiment par le point bas.
            water = WaterLedger.restore(current.compartments(), pending);
            pendingWater = List.of();
        } else if (previousModel != null
                && water.length == previousModel.compartments().size()) {
            water = FloodReconciler.reconcile(
                previousModel.grid(), previousModel.compartments(), water,
                current.grid(), current.compartments(), sea);
        } else {
            water = new double[current.compartments().size()];
        }

        previousModel = current;
        appliedGeneration = current.generation();
        waterSnapshot = water.clone();
    }
}

package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.pet.PetLedger.Keeper;
import fr.gabinsimond.waterline.mc.pet.PetLedger.Kept;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Donner un ordre à son familier, dans la fenêtre où l'on parle aux habitants. */
final class PetTalk {

    private PetTalk() {}

    static void open(ServerPlayer player, Pet pet) {
        Talk.show(player, pet, page(player, pet, mood(player, pet)));
    }

    private static String mood(ServerPlayer player, Pet pet) {
        Kept kept = Pets.kept(player, pet.species());
        if (kept == null) {
            return "";
        }
        if (Pets.sulking(player, kept)) {
            long left = (kept.sulks - player.server.overworld().getGameTime()) / 20;
            return kept.name + " boude encore " + Math.max(1, left) + " secondes. On l'a frappé.";
        }
        return switch (pet.species()) {
            case SINGE -> kept.working ? kept.name + " fouille déjà vos poches du regard. Il ramasse ce qui traîne."
                : kept.name + " se gratte l'oreille. Il ne ramasse rien.";
            case PERROQUET -> kept.working ? kept.name + " tourne la tête d'un côté, puis de l'autre. Il monte la garde."
                : kept.name + " lisse ses plumes. Il se tait.";
            case ERMITE -> kept.working ? kept.name + " fait claquer sa grosse pince. Il cherche du sable à fouiller."
                : kept.name + " rentre dans son coffret. Il laisse le sable tranquille.";
        };
    }

    private static Talk.Page page(ServerPlayer player, Pet pet, String text) {
        Species species = pet.species();
        Keeper keeper = PetLedger.of(player.server).peek(player.getUUID());
        Kept kept = keeper.pets.get(species);
        List<Talk.Reply> replies = new ArrayList<>();
        if (kept == null) {
            return new Talk.Page(text, List.of(Talk.bye()));
        }
        replies.add(new Talk.Reply(species.order(kept.working), true, change(pet, one -> one.working = !one.working)));
        if (species != Species.PERROQUET) {
            replies.add(Talk.ask(kept.perched ? "Marche à côté de moi" : "Monte sur mon épaule",
                change(pet, one -> one.perched = !one.perched)));
        }
        replies.add(Talk.ask("Que sais-tu faire ?", one -> page(one, pet, species.skill())));
        for (Species other : keeper.pets.keySet()) {
            if (other != species) {
                replies.add(Talk.ask("Appeler " + keeper.pets.get(other).name, leave(one -> Pets.send(one, other))));
            }
        }
        if (player.getInventory().contains(new ItemStack(PetRegistry.EMPTY_CAGE.get()))) {
            replies.add(Talk.ask("Mettre en cage", one -> new Talk.Page("En cage, " + kept.name
                + " devient un objet : il peut se donner, se vendre et se perdre.", List.of(
                    new Talk.Reply("Mettre en cage", true, leave(master -> Pets.cage(master, pet))),
                    Talk.ask("Non, reste", master -> page(master, pet, mood(master, pet)))))));
        }
        replies.add(Talk.ask("Rentre te reposer", leave(one -> Pets.send(one, null))));
        return new Talk.Page(text, replies);
    }

    private static Function<ServerPlayer, Talk.Page> change(Pet pet, Consumer<Kept> order) {
        return player -> {
            PetLedger ledger = PetLedger.of(player.server);
            Kept kept = ledger.keeper(player.getUUID()).pets.get(pet.species());
            if (kept == null) {
                return null;
            }
            order.accept(kept);
            ledger.setDirty();
            return page(player, pet, mood(player, pet));
        };
    }

    /** Un geste qui ferme la fenêtre. */
    private static Function<ServerPlayer, Talk.Page> leave(Consumer<ServerPlayer> deed) {
        return player -> {
            deed.accept(player);
            return null;
        };
    }
}

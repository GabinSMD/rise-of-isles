package fr.gabinsimond.waterline.core.quest;

import java.util.List;

/**
 * Une quête : une suite d'étapes. La première est toujours une conversation, celle où on la propose.
 *
 * @param after ce qu'il faut avoir fini pour qu'on la propose
 * @param story vrai pour le fil de l'histoire, faux pour un service rendu en passant
 * @param daily vrai si on peut la refaire chaque jour
 */
public record Quest(String id, String title, List<String> after, List<Stage> stages, boolean story, boolean daily) {

    public enum Kind { PARLER, APPORTER, CHASSER, ALLER, FAIT, AFFRONTER }

    /**
     * @param who   l'habitant qu'on va voir, vide quand l'étape se passe sans personne
     * @param goals combien de chaque chose ; vide pour une conversation
     */
    public record Stage(Kind kind, String who, List<Integer> goals) {

        public Stage {
            goals = List.copyOf(goals);
            if (goals.stream().anyMatch(goal -> goal < 1)) {
                throw new IllegalArgumentException("un but vaut au moins un");
            }
        }
    }

    public Quest {
        after = List.copyOf(after);
        stages = List.copyOf(stages);
        if (stages.isEmpty() || stages.get(0).kind() != Kind.PARLER || stages.get(0).who().isEmpty()) {
            throw new IllegalArgumentException("la quête « " + id + " » doit s'ouvrir par une conversation");
        }
    }
}

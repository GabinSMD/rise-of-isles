package fr.gabinsimond.waterline.core.guide;

import java.util.Optional;

/**
 * Où en est un nouveau venu. On lui montre la première chose qu'il n'a pas faite ; rien ne l'oblige à suivre
 * l'ordre, et ce qu'il fait de lui-même compte.
 *
 * @param talked    a parlé à quelqu'un du port
 * @param contract  tient un contrat en ce moment
 * @param afloat    a eu de quoi prendre la mer
 * @param chart     a ouvert la carte
 * @param honoured  a déjà livré un contrat
 */
public record FirstSteps(boolean talked, boolean contract, boolean afloat, boolean chart, boolean honoured) {

    /** Vide quand il n'y a plus rien à montrer. Abandonner son contrat ramène au tableau. */
    public Optional<FirstStep> current() {
        if (honoured) {
            return Optional.empty();
        }
        if (!contract) {
            return Optional.of(talked ? FirstStep.CONTRAT : FirstStep.PARLER);
        }
        if (!afloat) {
            return Optional.of(FirstStep.CANOT);
        }
        return Optional.of(chart ? FirstStep.LIVRER : FirstStep.CARTE);
    }
}

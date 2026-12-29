package fr.gabinsimond.waterline.core.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class FirstStepsTest {

    private static Optional<FirstStep> at(boolean talked, boolean contract, boolean afloat, boolean chart,
                                          boolean honoured) {
        return new FirstSteps(talked, contract, afloat, chart, honoured).current();
    }

    @Test
    void followsThePierToTheFirstPay() {
        assertEquals(Optional.of(FirstStep.PARLER), at(false, false, false, false, false));
        assertEquals(Optional.of(FirstStep.CONTRAT), at(true, false, false, false, false));
        assertEquals(Optional.of(FirstStep.CANOT), at(true, true, false, false, false));
        assertEquals(Optional.of(FirstStep.CARTE), at(true, true, true, false, false));
        assertEquals(Optional.of(FirstStep.LIVRER), at(true, true, true, true, false));
        assertEquals(Optional.empty(), at(true, false, true, true, true));
    }

    @Test
    void whatIsDoneAheadIsNotAskedAgain() {
        assertEquals(Optional.of(FirstStep.CANOT), at(false, true, false, false, false));
        assertEquals(Optional.of(FirstStep.LIVRER), at(false, true, true, true, false));
    }

    @Test
    void droppingTheContractLeadsBackToTheBoard() {
        assertEquals(Optional.of(FirstStep.CONTRAT), at(true, false, true, true, false));
    }
}

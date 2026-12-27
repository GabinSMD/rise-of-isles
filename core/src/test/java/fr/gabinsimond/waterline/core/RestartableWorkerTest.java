package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class RestartableWorkerTest {

    private final RestartableWorker worker = new RestartableWorker("test-worker");

    private void assertItWorks() throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        worker.submit(done::countDown);
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    @Test
    void aSecondWorldStillGetsItsHullsComputed() throws InterruptedException {
        assertItWorks();
        worker.stop(); // le joueur quitte son monde, la JVM reste
        assertItWorks();
    }

    @Test
    void stoppingAnIdleWorkerIsHarmless() throws InterruptedException {
        worker.stop();
        worker.stop();
        assertItWorks();
    }
}

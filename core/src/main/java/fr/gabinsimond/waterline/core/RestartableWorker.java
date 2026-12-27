package fr.gabinsimond.waterline.core;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Un thread de calcul unique, qu'on peut arrêter puis réemployer.
 *
 * <p>En solo, quitter un monde arrête le serveur intégré mais pas la JVM : le monde suivant
 * retrouve les mêmes champs statiques. Un pool arrêté une fois pour toutes y refuserait tout
 * travail, et ce refus remonterait jusqu'au tick du serveur. Le thread naît donc à la première
 * demande, et renaît après un arrêt.
 */
public final class RestartableWorker {

    private final String threadName;
    private ExecutorService pool;

    public RestartableWorker(String threadName) {
        this.threadName = threadName;
    }

    public synchronized void submit(Runnable task) {
        if (pool == null) {
            pool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, threadName);
                t.setDaemon(true);
                return t;
            });
        }
        pool.execute(task);
    }

    /** Abandonne le travail en attente. Le prochain {@link #submit} repart à neuf. */
    public synchronized void stop() {
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }
}

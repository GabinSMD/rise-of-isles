package fr.gabinsimond.waterline.mc;

import com.electronwill.nightconfig.core.file.FileWatcher;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.Util;

/**
 * Fait dormir le fil qui surveille les fichiers de configuration de Forge.
 *
 * <p>Night Config 3.6.4 ne le laisse dormir qu'un millième de milliseconde entre deux tours : il
 * prend plus de la moitié d'un cœur, pour rien, et chauffe les portables. La pause est une
 * constante, et arrêter la surveillance ferait échouer Forge quand un monde se ferme. À chaque
 * tour, le fil demande la liste des dossiers : c'est elle qui le fait patienter.
 *
 * <p>Sur Mac seulement. Java y relève lui-même les fichiers toutes les quelques secondes et donne un
 * seul signal par relevé. Ailleurs, une écriture en donne plusieurs : relevés d'un coup, Night
 * Config les ignore, et un réglage modifié à chaud sur le serveur ne serait plus lu.
 */
final class CalmWatcher {

    private static final long PAUSE = TimeUnit.MILLISECONDS.toNanos(500);

    private CalmWatcher() {}

    static void install() {
        if (Util.getPlatform() != Util.OS.OSX) {
            return;
        }
        try {
            install(FileWatcher.defaultInstance());
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Une autre version de la bibliothèque : le jeu marche sans nous, il chauffe seulement.
            Waterline.LOGGER.warn("La surveillance des réglages garde son rythme : {}", e.toString());
        }
    }

    @SuppressWarnings("unchecked")
    static void install(FileWatcher watcher) throws ReflectiveOperationException {
        Field thread = FileWatcher.class.getDeclaredField("thread");
        Field dirs = FileWatcher.class.getDeclaredField("watchedDirs");
        thread.setAccessible(true);
        dirs.setAccessible(true);
        Map<Object, Object> current = (Map<Object, Object>) dirs.get(watcher);
        if (!(current instanceof PacedMap)) {
            dirs.set(watcher, new PacedMap((Thread) thread.get(watcher), current));
        }
    }

    private static final class PacedMap extends ConcurrentHashMap<Object, Object> {

        private final transient Thread reader;

        PacedMap(Thread reader, Map<Object, Object> content) {
            super(content);
            this.reader = reader;
        }

        @Override
        public Collection<Object> values() {
            if (Thread.currentThread() == reader) {
                LockSupport.parkNanos(PAUSE);
            }
            return super.values();
        }
    }
}

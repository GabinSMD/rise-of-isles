package fr.gabinsimond.waterline.mc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.file.FileWatcher;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CalmWatcherTest {

    @Test
    void theWatcherRestsAndStillSeesChanges(@TempDir Path dir) throws Exception {
        Path before = Files.writeString(dir.resolve("avant.toml"), "a = 1");
        Path after = Files.writeString(Files.createDirectory(dir.resolve("monde")).resolve("apres.toml"), "a = 1");
        CountDownLatch seen = new CountDownLatch(2);
        FileWatcher watcher = new FileWatcher();
        try {
            watcher.addWatch(before, seen::countDown);
            CalmWatcher.install(watcher);
            watcher.addWatch(after, seen::countDown); // un monde ouvert plus tard

            Field thread = FileWatcher.class.getDeclaredField("thread");
            thread.setAccessible(true);
            long id = ((Thread) thread.get(watcher)).getId();
            var cpu = ManagementFactory.getThreadMXBean();
            Thread.sleep(200);
            long start = cpu.getThreadCpuTime(id);
            Thread.sleep(2000);
            long used = cpu.getThreadCpuTime(id) - start;
            assertTrue(used < TimeUnit.MILLISECONDS.toNanos(20), "le fil travaille encore : " + used + " ns en 2 s");

            // Un seul signal par fichier, comme sur Mac.
            FileTime later = FileTime.fromMillis(System.currentTimeMillis() + 60_000);
            Files.setLastModifiedTime(before, later);
            Files.setLastModifiedTime(after, later);
            assertTrue(seen.await(15, TimeUnit.SECONDS), "une modification n'a pas été vue");
        } finally {
            watcher.stop();
        }
    }
}

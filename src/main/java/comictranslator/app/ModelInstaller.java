package comictranslator.app;

import java.util.function.BooleanSupplier;

/** Downloads the translation model the first time the app is used. */
interface ModelInstaller {
    long DOWNLOAD_BYTES = 6_600_000_000L;

    interface Progress {
        void update(long done, long total);
    }

    boolean installed();

    /** Blocks until the download is finished or stopped. Continues an earlier download. */
    void download(Progress progress, BooleanSupplier stopped) throws Exception;
}

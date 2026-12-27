package app.morphe.extension.youtube.patches;

import app.morphe.extension.youtube.patches.components.ShortsFilter;
import app.morphe.extension.youtube.patches.playback.PlaybackSessionPatch;
import app.morphe.extension.youtube.settings.Settings;

@SuppressWarnings("unused")
public class DisableShortsResumingOnStartupPatch {

    /**
     * Injection point.
     */
    public static boolean disableShortsResumingOnStartup(boolean original) {
        return original
                && !ShortsFilter.BLOCK_SHORTS_EVERYWHERE
                && !Settings.DISABLE_SHORTS_RESUMING_ON_STARTUP.get()
                && !PlaybackSessionPatch.suppressNativeResume();
    }
}

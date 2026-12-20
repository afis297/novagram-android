package org.telegram.novagram;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/** Background half of the hourly pairing sync. */
public class NovagramSyncJob extends JobService {

    private static final String PEER_PREFS_NAME = "novagram_sync_peer";

    @Override
    public boolean onStartJob(JobParameters params) {
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return false;
            }
            SharedPreferences prefs = context.getSharedPreferences(PEER_PREFS_NAME, Context.MODE_PRIVATE);
            String ip = prefs.getString("ip", "");
            int port = prefs.getInt("port", 0);
            String secret = NovagramSyncCrypto.openSecret(prefs.getString("secret", ""));
            if (!NovagramTags.isLocalSyncHost(ip) || port <= 0 || port > 65535 || secret.isEmpty()) {
                return false;
            }
            NovagramTags.syncAllWithDesktop(ip, port, secret, new NovagramTags.SyncCallback() {
                @Override
                public void onSuccess(int count) {
                    jobFinished(params, false);
                }

                @Override
                public void onError(String error) {
                    jobFinished(params, true);
                }
            });
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}

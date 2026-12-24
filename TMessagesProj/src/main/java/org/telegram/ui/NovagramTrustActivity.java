package org.telegram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.novagram.NovagramTrust;
import org.telegram.novagram.NovagramUpdater;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * Trust & version screen: shows build provenance and integrity hashes so the
 * installed APK can be checked against a published release.
 */
public class NovagramTrustActivity extends UniversalFragment {

    private static final int ID_COPY_SIGNING = 1;
    private static final int ID_COPY_APK_HASH = 2;
    private static final int ID_COPY_REPORT = 3;
    private static final int ID_OPEN_RELEASES = 4;
    private static final String REPO_URL = "https://github.com/afis297/novagram-android";
    private static final String RELEASES_URL = REPO_URL + "/releases";

    private String apkSha256;
    private boolean hashLoading;
    private boolean destroyed;

    @Override
    protected CharSequence getTitle() {
        return LocaleController.getString(R.string.NovagramTrustTitle);
    }

    @Override
    public void setTitleOverlayText(String title, int titleId, Runnable action) {
        // Keep the screen title readable even while offline.
    }

    @Override
    public void onResume() {
        super.onResume();
        ensureApkHash();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        final String version = NovagramTrust.getVersionName(context);
        final String buildVersion = BuildVars.BUILD_VERSION_STRING;
        final String versionValue = version.equals(buildVersion)
                ? version
                : version + " (" + buildVersion + ")";
        final String commit = (BuildVars.NOVAGRAM_GIT_COMMIT == null
                || BuildVars.NOVAGRAM_GIT_COMMIT.isEmpty()
                || "unknown".equals(BuildVars.NOVAGRAM_GIT_COMMIT))
                ? "?"
                : BuildVars.NOVAGRAM_GIT_COMMIT;
        final String treeState = LocaleController.getString(BuildVars.NOVAGRAM_GIT_DIRTY
                ? R.string.NovagramTrustDirty
                : R.string.NovagramTrustClean);
        final String cert = NovagramTrust.getSigningCertSha256(context);

        final StringBuilder build = new StringBuilder();
        build.append(LocaleController.getString(R.string.NovagramTrustVersion))
                .append(": ").append(versionValue).append('\n');
        build.append(LocaleController.getString(R.string.NovagramTrustVersionCode))
                .append(": ").append(NovagramTrust.getVersionCode(context)).append('\n');
        build.append(LocaleController.getString(R.string.NovagramTrustCommit))
                .append(": ").append(commit).append(" · ").append(treeState).append('\n');
        build.append(LocaleController.getString(R.string.NovagramTrustBuildTime))
                .append(": ").append(NovagramTrust.formatBuildTime(BuildVars.NOVAGRAM_BUILD_TIME)).append('\n');
        build.append(LocaleController.getString(R.string.NovagramTrustPackage))
                .append(": ").append(context.getPackageName()).append('\n');
        build.append(LocaleController.getString(R.string.NovagramTrustType))
                .append(": ").append(LocaleController.getString(BuildVars.DEBUG_VERSION
                        ? R.string.NovagramTrustDebugBuild
                        : R.string.NovagramTrustReleaseBuild))
                .append('\n')
                .append("Канал обновлений: ")
                .append(NovagramUpdater.isBetaChannel() ? "Тестовый (beta)" : "Стабильный")
                .append('\n')
                .append("Репозиторий: ").append(REPO_URL);

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramTrustBuildHeader)));
        items.add(UItem.asShadow(build.toString()));

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramTrustIntegrityHeader)));
        items.add(UItem.asShadow(
                LocaleController.getString(R.string.NovagramTrustSigning)
                        + ":\n" + wrapHex(cert)));
        items.add(UItem.asShadow(
                LocaleController.getString(R.string.NovagramTrustApkHash)
                        + ":\n" + (apkSha256 != null
                                ? wrapHex(apkSha256)
                                : LocaleController.getString(R.string.NovagramTrustComputing))));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramTrustInfo)));

        items.add(UItem.asButton(ID_COPY_SIGNING,
                LocaleController.getString(R.string.NovagramTrustCopyCert)));
        items.add(UItem.asButton(ID_COPY_APK_HASH,
                LocaleController.getString(R.string.NovagramTrustCopyApk)));
        items.add(UItem.asButton(ID_COPY_REPORT,
                LocaleController.getString(R.string.NovagramTrustCopy)));
        items.add(UItem.asButton(ID_OPEN_RELEASES,
                "Открыть релизы на GitHub"));
    }

    private String wrapHex(String hash) {
        if (hash == null || hash.length() <= 16) {
            return hash != null ? hash : "?";
        }
        final StringBuilder out = new StringBuilder(hash.length() + 4);
        for (int i = 0; i < hash.length(); i += 16) {
            if (i > 0) {
                out.append('\n');
            }
            out.append(hash, i, Math.min(hash.length(), i + 16));
        }
        return out.toString();
    }

    private void ensureApkHash() {
        if (apkSha256 != null || hashLoading) {
            return;
        }
        final Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        hashLoading = true;
        final String apkPath = NovagramTrust.getApkPath(context);
        new Thread(() -> {
            final String hash = NovagramTrust.sha256File(apkPath);
            AndroidUtilities.runOnUIThread(() -> {
                hashLoading = false;
                if (destroyed) {
                    return;
                }
                apkSha256 = hash;
                updateList();
            });
        }, "NovagramApkSha256").start();
    }

    private void updateList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void copyText(String label, String text) {
        android.content.Context context = getParentActivity();
        if (context == null) {
            context = ApplicationLoader.applicationContext;
        }
        if (context == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(context, R.string.NovagramTrustCopied, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        if (item.id == ID_COPY_SIGNING) {
            copyText("NovaGram signing cert SHA-256",
                    NovagramTrust.getSigningCertSha256(context));
        } else if (item.id == ID_COPY_APK_HASH) {
            if (apkSha256 != null) {
                copyText("NovaGram APK SHA-256", apkSha256);
            } else {
                ensureApkHash();
                Toast.makeText(context,
                        R.string.NovagramTrustComputing,
                        Toast.LENGTH_SHORT).show();
            }
        } else if (item.id == ID_COPY_REPORT) {
            copyText("NovaGram build report",
                    NovagramTrust.buildReport(
                            context,
                            apkSha256,
                            NovagramTrust.getSigningCertSha256(context)));
        } else if (item.id == ID_OPEN_RELEASES) {
            org.telegram.messenger.browser.Browser.openUrl(
                    getParentActivity() != null ? getParentActivity() : context,
                    RELEASES_URL);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }
}

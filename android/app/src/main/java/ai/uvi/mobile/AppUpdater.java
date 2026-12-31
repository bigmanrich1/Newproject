package ai.uvi.mobile;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

final class AppUpdater {
    private static final int REQUEST_INSTALL_PERMISSION = 81;
    private static final String APK_URL =
            "https://github.com/bigmanrich1/Newproject/releases/latest/download/app-debug.apk";
    private static final String PREFS_NAME = "uvi_app_updates";
    private static final String DOWNLOAD_ID_KEY = "download_id";
    private static final String APK_MIME_TYPE = "application/vnd.android.package-archive";

    private final Activity activity;
    private final DownloadManager downloadManager;
    private final SharedPreferences preferences;
    private BroadcastReceiver receiver;

    AppUpdater(Activity activity) {
        this.activity = activity;
        downloadManager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        preferences = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    void registerReceiver() {
        if (receiver != null) return;
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (completedId == preferences.getLong(DOWNLOAD_ID_KEY, -2)) {
                    openDownloadedInstaller(completedId);
                }
            }
        };
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            activity.registerReceiver(receiver, filter);
        }
    }

    void unregisterReceiver() {
        if (receiver == null) return;
        activity.unregisterReceiver(receiver);
        receiver = null;
    }

    void onInstallPermissionResult() {
        if (canInstallPackages()) {
            downloadAndInstall();
        } else {
            showMessage("Allow Uvi Mobile to install updates, then try again.");
        }
    }

    void downloadAndInstall() {
        if (!canInstallPackages()) {
            Intent settings = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivityForResult(settings, REQUEST_INSTALL_PERMISSION);
            return;
        }

        long existingId = preferences.getLong(DOWNLOAD_ID_KEY, -1);
        if (existingId >= 0 && downloadStatus(existingId) == DownloadManager.STATUS_SUCCESSFUL) {
            openDownloadedInstaller(existingId);
            return;
        }

        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(APK_URL))
                .setTitle("Uvi Mobile update")
                .setDescription("Downloading the latest Uvi Mobile app.")
                .setMimeType(APK_MIME_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(
                        activity, Environment.DIRECTORY_DOWNLOADS, "uvi-mobile-update.apk");
        try {
            long downloadId = downloadManager.enqueue(request);
            preferences.edit().putLong(DOWNLOAD_ID_KEY, downloadId).apply();
            showMessage("Downloading Uvi Mobile. Android will ask before installing it.");
        } catch (SecurityException | IllegalArgumentException e) {
            showMessage("Could not start the Uvi Mobile download.");
        }
    }

    private boolean canInstallPackages() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || activity.getPackageManager().canRequestPackageInstalls();
    }

    private int downloadStatus(long downloadId) {
        try (Cursor cursor = downloadManager.query(new DownloadManager.Query().setFilterById(downloadId))) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
            return -1;
        }
    }

    private void openDownloadedInstaller(long downloadId) {
        if (downloadStatus(downloadId) != DownloadManager.STATUS_SUCCESSFUL) {
            preferences.edit().remove(DOWNLOAD_ID_KEY).apply();
            showMessage("The Uvi Mobile download failed. Please try again.");
            return;
        }
        Uri apkUri = downloadManager.getUriForDownloadedFile(downloadId);
        if (apkUri == null) {
            preferences.edit().remove(DOWNLOAD_ID_KEY).apply();
            showMessage("The downloaded app could not be opened. Please try again.");
            return;
        }

        Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, APK_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        install.setClipData(ClipData.newRawUri("Uvi Mobile update", apkUri));
        try {
            activity.startActivity(install);
        } catch (ActivityNotFoundException | SecurityException e) {
            showMessage("Android could not open the app installer.");
        }
    }

    private void showMessage(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    static int installPermissionRequestCode() {
        return REQUEST_INSTALL_PERMISSION;
    }
}

package com.wezing.russia;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public class UpdateInstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        );

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmation != null) {
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirmation);
            }

        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            context.getSharedPreferences("wezing_settings", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("show_update_thanks", true)
                .commit();

        } else {
            String message = intent.getStringExtra(
                PackageInstaller.EXTRA_STATUS_MESSAGE
            );

            Toast.makeText(
                context,
                "Ошибка установки: " + message,
                Toast.LENGTH_LONG
            ).show();
        }
    }
}

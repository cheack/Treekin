package app.familygem;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import app.familygem.constant.Extra;

/**
 * This BroadcastReceiver has a double function:
 * - Receives intent from Notifier to create notifications
 * - Receives ACTION_BOOT_COMPLETED after reboot to restore notifications saved in settings.json
 */
public class NotifyReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        // Sets again alarms after reboot
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            new Notifier(context, null, 0, Notifier.What.REBOOT);
        } else { // Creates notification
            // GENI-HOOK an alarm planned for a preserved standalone tree (before the upgrade) posts nothing
            int alarmTree = intent.getIntExtra(Extra.TREE_ID, 0);
            if (app.familygem.geni.GeniGlue.registrationRead() && !app.familygem.geni.GeniGlue.isEligible(alarmTree)) return;
            Intent notifyIntent = new Intent(context, TreesActivity.class)
                    .putExtra(Notifier.TREE_ID_KEY, intent.getIntExtra(Extra.TREE_ID, 0))
                    .putExtra(Notifier.PERSON_ID_KEY, intent.getStringExtra(Extra.PERSON_ID));
            PendingIntent pendingIntent = PendingIntent.getActivity(context, intent.getIntExtra(Extra.ID, 1),
                    notifyIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, Notifier.CHANNEL_ID)
                    .setContentTitle(intent.getStringExtra(Extra.TITLE))
                    .setContentText(intent.getStringExtra(Extra.TEXT))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_EVENT)
                    .setSmallIcon(R.drawable.cherokee_tree);

            // GENI-HOOK without the notification permission (API 33+) posting would throw: stay quiet
            if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
            notificationManager.notify(intent.getIntExtra(Extra.ID, 1), builder.build());
        }
    }
}

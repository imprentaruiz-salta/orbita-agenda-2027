package com.orbita.agenda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String title = intent.getStringExtra("title");
        String body = intent.getStringExtra("body");
        if (title == null || title.isEmpty()) title = "Órbita · Recordatorio";
        if (body == null) body = "Es hora de revisar tu agenda.";
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("orbita_reminders") == null) {
            NotificationChannel c = new NotificationChannel("orbita_reminders", "Recordatorios Órbita", NotificationManager.IMPORTANCE_HIGH);
            c.enableVibration(true); nm.createNotificationChannel(c);
        }
        Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        int f = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent content = PendingIntent.getActivity(context, 1, open, f);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(context, "orbita_reminders") : new Notification.Builder(context);
        b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(content).setCategory(Notification.CATEGORY_REMINDER).setDefaults(Notification.DEFAULT_ALL);
        nm.notify((int)(System.currentTimeMillis() & 0x7fffffff), b.build());
    }
}

package com.edy.foco;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Mostra a notificação de lembrete e reagenda tudo após reiniciar o celular.
 * Os lembretes ficam guardados em SharedPreferences como JSON:
 * [{id, title, body, at}] com "at" em milissegundos.
 */
public class ReminderReceiver extends BroadcastReceiver {

    static final String PREFS = "foco_lembretes";
    static final String KEY_JSON = "lembretes_json";
    private static final String CHANNEL = "lembretes";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            String json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_JSON, "[]");
            scheduleAll(context, json);
            return;
        }
        String title = intent.getStringExtra("title");
        String body = intent.getStringExtra("body");
        int id = intent.getIntExtra("id", 1);
        showNotification(context, id,
                title != null ? title : "foco",
                body != null ? body : "");
    }

    /** Cancela os alarmes antigos e agenda os da lista. Retorna quantos ficaram. */
    static int scheduleAll(Context context, String json) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return 0;

        // Cancela a leva anterior.
        try {
            JSONArray old = new JSONArray(prefs.getString(KEY_JSON, "[]"));
            for (int i = 0; i < old.length(); i++) {
                int id = old.getJSONObject(i).optInt("id", 0);
                alarms.cancel(pendingIntent(context, id, "", ""));
            }
        } catch (Exception ignored) {
        }

        prefs.edit().putString(KEY_JSON, json).apply();

        int scheduled = 0;
        long now = System.currentTimeMillis();
        try {
            JSONArray list = new JSONArray(json);
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.getJSONObject(i);
                long at = item.optLong("at", 0);
                if (at <= now) continue;
                PendingIntent pi = pendingIntent(context,
                        item.optInt("id", i + 1),
                        item.optString("title", "foco"),
                        item.optString("body", ""));
                // Inexato de propósito: não exige permissão especial de alarme
                // exato e o Android entrega perto do horário, mesmo em repouso.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                scheduled++;
            }
        } catch (Exception ignored) {
        }
        return scheduled;
    }

    private static PendingIntent pendingIntent(Context context, int id, String title, String body) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.putExtra("id", id);
        intent.putExtra("title", title);
        intent.putExtra("body", body);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, id, intent, flags);
    }

    private void showNotification(Context context, int id, String title, String body) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, "Lembretes do foco", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Avisos nos horários das suas tarefas e metas");
            manager.createNotificationChannel(channel);
        }

        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentIntent =
                PendingIntent.getActivity(context, id, open, flags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_foco)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setColor(Color.parseColor("#6fce97"))
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .setDefaults(Notification.DEFAULT_ALL)
                .build();
        try {
            manager.notify(id, notification);
        } catch (SecurityException ignored) {
            // Sem permissão de notificação: nada a fazer.
        }
    }
}

package com.orbita.agenda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        // Reminder restoration from the app's private saved data will be wired after native app storage migration.
        // Intentionally avoid inventing or exposing agenda content in broadcast intents.
    }
}

package com.bookhighlighter.offline;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.bookhighlighter.offline.data.SettingsStore;

public class BookHighlighterApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        SettingsStore settingsStore = new SettingsStore(this);
        if ("dark".equals(settingsStore.getTheme())) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }
    }
}

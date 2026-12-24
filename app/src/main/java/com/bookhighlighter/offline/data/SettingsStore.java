package com.bookhighlighter.offline.data;

import android.content.Context;
import android.content.SharedPreferences;

public class SettingsStore {

    private static final String PREF_NAME = "arabic_mobile_reader_settings_v1";

    private static final String KEY_THEME = "theme";
    private static final String KEY_NIGHT_INVERT = "nightInvertPage";
    private static final String KEY_LOCK_WIDTH = "lockWidth";
    private static final String KEY_LOCK_ZOOM = "lockZoom";
    private static final String KEY_KEEP_AWAKE = "keepScreenAwake";
    private static final String KEY_ENHANCE_INK = "enhanceInk";
    private static final String KEY_PAGE_CONTRAST = "pageContrast";
    private static final String KEY_PAGE_WARMTH = "pageWarmth";
    private static final String KEY_LIGHTING_BALANCE = "paperLightingBalance";
    private static final String KEY_PAPER_TONE = "paperTonePreset";
    private static final String KEY_AUTO_SCROLL_SPEED = "autoScrollSpeed";
    private static final String KEY_MAGNIFIER_ZOOM = "magnifierZoom";
    private static final String KEY_RULER_HEIGHT = "readingRulerHeight";
    private static final String KEY_CHAR_READER_CPS = "charReaderCps";
    private static final String KEY_TXT_FONT_SIZE = "txtFontSize";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_HIGHLIGHT_COLOR = "highlightColor";
    private static final String KEY_HIGHLIGHT_KIND = "highlightKind";
    private static final String KEY_PEN_TYPE = "penType";
    private static final String KEY_DRAW_STRAIGHT = "drawStraightLine";
    private static final String KEY_STROKE_WIDTH = "strokeWidth";
    private static final String KEY_STROKE_OPACITY = "strokeOpacity";
    private static final String KEY_OCR_LANG = "ocrLang";
    private static final String KEY_TAP_CENTER = "tapCenterAction";
    private static final String KEY_DOUBLE_TAP = "doubleTapAction";
    private static final String KEY_TAP_RIGHT = "tapRightEdgeAction";
    private static final String KEY_TAP_LEFT = "tapLeftEdgeAction";
    private static final String KEY_LONG_PRESS = "longPressAction";
    private static final String KEY_LAST_DOC_ID = "lastOpenedDocId";

    private final SharedPreferences prefs;

    public SettingsStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getTheme() {
        return prefs.getString(KEY_THEME, "light");
    }

    public void setTheme(String theme) {
        prefs.edit().putString(KEY_THEME, "dark".equals(theme) ? "dark" : "light").apply();
    }

    public boolean isNightInvertPage() {
        return prefs.getBoolean(KEY_NIGHT_INVERT, true);
    }

    public void setNightInvertPage(boolean value) {
        prefs.edit().putBoolean(KEY_NIGHT_INVERT, value).apply();
    }

    public boolean isLockWidth() {
        return prefs.getBoolean(KEY_LOCK_WIDTH, true);
    }

    public void setLockWidth(boolean value) {
        prefs.edit().putBoolean(KEY_LOCK_WIDTH, value).apply();
    }

    public boolean isLockZoom() {
        return prefs.getBoolean(KEY_LOCK_ZOOM, false);
    }

    public void setLockZoom(boolean value) {
        prefs.edit().putBoolean(KEY_LOCK_ZOOM, value).apply();
    }

    public boolean isKeepScreenAwake() {
        return prefs.getBoolean(KEY_KEEP_AWAKE, false);
    }

    public void setKeepScreenAwake(boolean value) {
        prefs.edit().putBoolean(KEY_KEEP_AWAKE, value).apply();
    }

    public boolean isEnhanceInk() {
        return prefs.getBoolean(KEY_ENHANCE_INK, false);
    }

    public void setEnhanceInk(boolean value) {
        prefs.edit().putBoolean(KEY_ENHANCE_INK, value).apply();
    }

    public int getPageContrast() {
        return prefs.getInt(KEY_PAGE_CONTRAST, 100);
    }

    public void setPageContrast(int value) {
        prefs.edit().putInt(KEY_PAGE_CONTRAST, value).apply();
    }

    public int getPageWarmth() {
        return prefs.getInt(KEY_PAGE_WARMTH, 0);
    }

    public void setPageWarmth(int value) {
        prefs.edit().putInt(KEY_PAGE_WARMTH, value).apply();
    }

    public int getPaperLightingBalance() {
        return prefs.getInt(KEY_LIGHTING_BALANCE, 0);
    }

    public void setPaperLightingBalance(int value) {
        prefs.edit().putInt(KEY_LIGHTING_BALANCE, value).apply();
    }

    public String getPaperTonePreset() {
        return prefs.getString(KEY_PAPER_TONE, "auto");
    }

    public void setPaperTonePreset(String value) {
        prefs.edit().putString(KEY_PAPER_TONE, value).apply();
    }

    public float getAutoScrollSpeed() {
        return prefs.getFloat(KEY_AUTO_SCROLL_SPEED, 1f);
    }

    public void setAutoScrollSpeed(float value) {
        prefs.edit().putFloat(KEY_AUTO_SCROLL_SPEED, value).apply();
    }

    public float getMagnifierZoom() {
        return prefs.getFloat(KEY_MAGNIFIER_ZOOM, 2.2f);
    }

    public void setMagnifierZoom(float value) {
        prefs.edit().putFloat(KEY_MAGNIFIER_ZOOM, value).apply();
    }

    public int getReadingRulerHeight() {
        return prefs.getInt(KEY_RULER_HEIGHT, 42);
    }

    public void setReadingRulerHeight(int value) {
        prefs.edit().putInt(KEY_RULER_HEIGHT, value).apply();
    }

    public int getCharReaderCps() {
        return prefs.getInt(KEY_CHAR_READER_CPS, 10);
    }

    public void setCharReaderCps(int value) {
        prefs.edit().putInt(KEY_CHAR_READER_CPS, value).apply();
    }

    public int getTxtFontSize() {
        return prefs.getInt(KEY_TXT_FONT_SIZE, 19);
    }

    public void setTxtFontSize(int value) {
        prefs.edit().putInt(KEY_TXT_FONT_SIZE, value).apply();
    }

    public float getZoom() {
        return prefs.getFloat(KEY_ZOOM, 1f);
    }

    public void setZoom(float value) {
        prefs.edit().putFloat(KEY_ZOOM, value).apply();
    }

    public String getHighlightColor() {
        return prefs.getString(KEY_HIGHLIGHT_COLOR, "yellow");
    }

    public void setHighlightColor(String value) {
        prefs.edit().putString(KEY_HIGHLIGHT_COLOR, value).apply();
    }

    public String getHighlightKind() {
        return prefs.getString(KEY_HIGHLIGHT_KIND, "stroke");
    }

    public void setHighlightKind(String value) {
        prefs.edit().putString(KEY_HIGHLIGHT_KIND, value).apply();
    }

    public String getPenType() {
        return prefs.getString(KEY_PEN_TYPE, "highlighter");
    }

    public void setPenType(String value) {
        prefs.edit().putString(KEY_PEN_TYPE, value).apply();
    }

    public boolean isDrawStraightLine() {
        return prefs.getBoolean(KEY_DRAW_STRAIGHT, false);
    }

    public void setDrawStraightLine(boolean value) {
        prefs.edit().putBoolean(KEY_DRAW_STRAIGHT, value).apply();
    }

    public int getStrokeWidth() {
        return prefs.getInt(KEY_STROKE_WIDTH, 14);
    }

    public void setStrokeWidth(int value) {
        prefs.edit().putInt(KEY_STROKE_WIDTH, value).apply();
    }

    public int getStrokeOpacity() {
        return prefs.getInt(KEY_STROKE_OPACITY, 45);
    }

    public void setStrokeOpacity(int value) {
        prefs.edit().putInt(KEY_STROKE_OPACITY, value).apply();
    }

    public String getOcrLang() {
        return prefs.getString(KEY_OCR_LANG, "ara+eng");
    }

    public void setOcrLang(String value) {
        prefs.edit().putString(KEY_OCR_LANG, value).apply();
    }

    public String getTapCenterAction() {
        return prefs.getString(KEY_TAP_CENTER, "toggleFocus");
    }

    public void setTapCenterAction(String value) {
        prefs.edit().putString(KEY_TAP_CENTER, value).apply();
    }

    public String getDoubleTapAction() {
        return prefs.getString(KEY_DOUBLE_TAP, "toggleZoom");
    }

    public void setDoubleTapAction(String value) {
        prefs.edit().putString(KEY_DOUBLE_TAP, value).apply();
    }

    public String getTapRightEdgeAction() {
        return prefs.getString(KEY_TAP_RIGHT, "none");
    }

    public void setTapRightEdgeAction(String value) {
        prefs.edit().putString(KEY_TAP_RIGHT, value).apply();
    }

    public String getTapLeftEdgeAction() {
        return prefs.getString(KEY_TAP_LEFT, "none");
    }

    public void setTapLeftEdgeAction(String value) {
        prefs.edit().putString(KEY_TAP_LEFT, value).apply();
    }

    public String getLongPressAction() {
        return prefs.getString(KEY_LONG_PRESS, "none");
    }

    public void setLongPressAction(String value) {
        prefs.edit().putString(KEY_LONG_PRESS, value).apply();
    }

    public String getLastOpenedDocId() {
        return prefs.getString(KEY_LAST_DOC_ID, "");
    }

    public void setLastOpenedDocId(String docId) {
        prefs.edit().putString(KEY_LAST_DOC_ID, docId == null ? "" : docId).apply();
    }
}

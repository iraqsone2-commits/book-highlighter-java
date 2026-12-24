package com.bookhighlighter.offline.ui;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;

public final class PageColorFilterHelper {

    private PageColorFilterHelper() {
    }

    public static ColorMatrixColorFilter buildFilter(
            boolean isDark,
            boolean nightInvert,
            boolean enhanceInk,
            int contrastPercent,
            int warmthPercent,
            String paperTonePreset
    ) {
        boolean hasTone = paperTonePreset != null && !"auto".equals(paperTonePreset) && !"white".equals(paperTonePreset);
        if (!(isDark && nightInvert) && !enhanceInk && contrastPercent == 100 && warmthPercent <= 0 && !hasTone) {
            return null;
        }

        ColorMatrix result = new ColorMatrix();

        if (enhanceInk) {
            ColorMatrix gray = new ColorMatrix();
            gray.setSaturation(0f);
            result.postConcat(gray);

            float c = 1.48f;
            float t = (-0.5f * c + 0.5f) * 255f + 8f;
            ColorMatrix ink = new ColorMatrix(new float[]{
                    c, 0, 0, 0, t,
                    0, c, 0, 0, t,
                    0, 0, c, 0, t,
                    0, 0, 0, 1, 0
            });
            result.postConcat(ink);
        }

        if (contrastPercent != 100) {
            float c = Math.max(0.6f, Math.min(2.0f, contrastPercent / 100f));
            float t = (-0.5f * c + 0.5f) * 255f;
            ColorMatrix cm = new ColorMatrix(new float[]{
                    c, 0, 0, 0, t,
                    0, c, 0, 0, t,
                    0, 0, c, 0, t,
                    0, 0, 0, 1, 0
            });
            result.postConcat(cm);
        }

        if (warmthPercent > 0) {
            float w = Math.min(1f, warmthPercent / 100f);
            ColorMatrix warm = new ColorMatrix(new float[]{
                    1f, 0, 0, 0, w * 10f,
                    0, 1f - (w * 0.04f), 0, 0, w * 2f,
                    0, 0, 1f - (w * 0.24f), 0, 0,
                    0, 0, 0, 1, 0
            });
            result.postConcat(warm);
        }

        if (hasTone) {
            float r = 1f, g = 1f, b = 1f;
            if ("cream".equals(paperTonePreset)) {
                r = 1.0f; g = 0.96f; b = 0.87f;
            } else if ("aged".equals(paperTonePreset)) {
                r = 0.98f; g = 0.91f; b = 0.77f;
            } else if ("gray".equals(paperTonePreset)) {
                r = 0.89f; g = 0.90f; b = 0.91f;
            }
            ColorMatrix tone = new ColorMatrix(new float[]{
                    r, 0, 0, 0, 0,
                    0, g, 0, 0, 0,
                    0, 0, b, 0, 0,
                    0, 0, 0, 1, 0
            });
            result.postConcat(tone);
        }

        if (isDark && nightInvert) {
            ColorMatrix invert = new ColorMatrix(new float[]{
                    -0.91f, 0, 0, 0, 238f,
                    0, -0.90f, 0, 0, 235f,
                    0, 0, -0.87f, 0, 228f,
                    0, 0, 0, 1, 0
            });
            result.postConcat(invert);
        }

        return new ColorMatrixColorFilter(result);
    }
}

package org.telegram.ui.Components;

import android.os.SystemClock;
import android.text.SpannableString;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.Reactions.HwEmojis;

import java.util.ArrayList;

public class EllipsizeSpanAnimator {

    private static final long FRAME_DELAY_MS = 50L;
    private static final long CYCLE_MS = 1700L;

    private final TextAlphaSpan[] ellSpans = new TextAlphaSpan[]{new TextAlphaSpan(), new TextAlphaSpan(), new TextAlphaSpan()};

    boolean attachedToWindow;
    public ArrayList<View> ellipsizedViews = new ArrayList<>();

    private boolean animating;
    private long animStartTime;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!animating) {
                return;
            }
            updateSpans(SystemClock.uptimeMillis() - animStartTime);
            AndroidUtilities.runOnUIThread(this, FRAME_DELAY_MS);
        }
    };

    public EllipsizeSpanAnimator(View parentView) {
    }

    private void startAnimator() {
        if (animating) {
            return;
        }
        animating = true;
        animStartTime = SystemClock.uptimeMillis();
        AndroidUtilities.runOnUIThread(ticker);
    }

    private void stopAnimator() {
        animating = false;
        AndroidUtilities.cancelRunOnUIThread(ticker);
    }

    private void updateSpans(long elapsed) {
        final long t = Math.max(0, elapsed) % CYCLE_MS;
        for (int i = 0; i < ellSpans.length; i++) {
            int alpha;
            if (t < 1000L) {
                float a = Math.min(1f, Math.max(0f, (t - i * 150L) / 300f));
                alpha = (int) (a * 255f + 0.5f);
            } else if (t < 1400L) {
                float a = 1f - (t - 1000L) / 400f;
                alpha = (int) (Math.max(0f, Math.min(1f, a)) * 255f + 0.5f);
            } else {
                alpha = 0;
            }
            ellSpans[i].setAlpha(alpha);
        }
        if (!HwEmojis.isHwEnabled()) {
            for (int i = 0; i < ellipsizedViews.size(); i++) {
                ellipsizedViews.get(i).invalidate();
            }
        }
    }

    public void wrap(SpannableString string, int start) {
        string.setSpan(ellSpans[0], start, start + 1, 0);
        string.setSpan(ellSpans[1], start + 1, start + 2, 0);
        string.setSpan(ellSpans[2], start + 2, start + 3, 0);
    }

    public void onAttachedToWindow() {
        attachedToWindow = true;
        if (!ellipsizedViews.isEmpty() && !animating) {
            startAnimator();
        }
    }

    public void onDetachedFromWindow() {
        attachedToWindow = false;
        stopAnimator();
    }

    public void reset() {
        for (TextAlphaSpan s : ellSpans) {
            s.setAlpha(0);
        }
    }

    public void addView(View view) {
        boolean wasEmpty = ellipsizedViews.isEmpty();
        if (!ellipsizedViews.contains(view)) {
            ellipsizedViews.add(view);
        }
        if (wasEmpty) {
            startAnimator();
        }
    }

    public void removeView(View view) {
        ellipsizedViews.remove(view);
        if (ellipsizedViews.isEmpty()) {
            stopAnimator();
        }
    }

    public static class TextAlphaSpan extends CharacterStyle {
        private int alpha;

        public TextAlphaSpan() {
            this.alpha = 0;
        }
        public TextAlphaSpan(float alpha) {
            this.alpha = (int) (alpha * 255f);
        }

        public TextAlphaSpan(int alpha) {
            this.alpha = alpha;
        }

        public void setAlpha(int alpha) {
            this.alpha = alpha;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            tp.setAlpha((int) (tp.getAlpha() * (alpha / 255f)));
        }
    }
}

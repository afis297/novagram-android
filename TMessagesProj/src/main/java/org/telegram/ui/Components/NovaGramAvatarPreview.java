package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

/** Nagram-style inline profile preview for the avatar corner slider using the user's real avatar. */
public class NovaGramAvatarPreview extends FrameLayout {

    private final BackupImageView avatarView;
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int percent;

    public NovaGramAvatarPreview(Context context) {
        this(context, UserConfig.selectedAccount);
    }

    public NovaGramAvatarPreview(Context context, int currentAccount) {
        super(context);
        setWillNotDraw(false);
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        avatarView = new BackupImageView(context);
        TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();
        AvatarDrawable avatarDrawable = new AvatarDrawable(user);
        avatarView.setForUserOrChat(user, avatarDrawable);
        addView(avatarView, LayoutHelper.createFrame(56, 56, Gravity.LEFT | Gravity.CENTER_VERTICAL, 20, 0, 0, 0));
    }

    public void setPercent(int percent) {
        this.percent = Math.max(0, Math.min(100, percent));
        int radiusPx = AndroidUtilities.dp(28f * (this.percent / 100f));
        avatarView.setRoundRadius(radiusPx);
        avatarView.invalidate();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(88), MeasureSpec.EXACTLY)
        );
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final int w = getWidth();
        final int h = getHeight();
        final int lineLeft = AndroidUtilities.dp(20 + 56 + 16);
        final int topBase = (h - AndroidUtilities.dp(56)) / 2;

        linePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        linePaint.setAlpha(70);
        rect.set(lineLeft, topBase + AndroidUtilities.dp(10), w - AndroidUtilities.dp(88), topBase + AndroidUtilities.dp(20));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(5), AndroidUtilities.dp(5), linePaint);

        linePaint.setAlpha(45);
        rect.set(lineLeft, topBase + AndroidUtilities.dp(28), w - AndroidUtilities.dp(124), topBase + AndroidUtilities.dp(36));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(4), AndroidUtilities.dp(4), linePaint);

        rect.set(lineLeft, topBase + AndroidUtilities.dp(42), w - AndroidUtilities.dp(160), topBase + AndroidUtilities.dp(48));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(3), AndroidUtilities.dp(3), linePaint);

        linePaint.setAlpha(55);
        rect.set(w - AndroidUtilities.dp(60), topBase + AndroidUtilities.dp(8), w - AndroidUtilities.dp(20), topBase + AndroidUtilities.dp(24));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(8), AndroidUtilities.dp(8), linePaint);
    }
}

package org.telegram.novagram;

import android.graphics.drawable.Drawable;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.VectorAvatarThumbDrawable;

/**
 * Avatar corners as a percentage of the circular radius: 100 keeps the circle, 0 makes a square.
 * Ported from Nagram. Forums and communities keep their own shape.
 */
public final class NovagramAvatarCorners {

    public static final int DEFAULT_PERCENT = 100;

    private NovagramAvatarCorners() {
    }

    public static int percent() {
        return Math.max(0, Math.min(DEFAULT_PERCENT, NovagramConfig.avatarCorners));
    }

    public static boolean isCustom() {
        return percent() != DEFAULT_PERCENT;
    }

    /** Scales a radius the caller chose for a circular avatar. */
    public static int scale(int radius) {
        final int percent = percent();
        return percent == DEFAULT_PERCENT ? radius : Math.round(radius * percent / 100f);
    }

    public static float scale(float radius) {
        final int percent = percent();
        return percent == DEFAULT_PERCENT ? radius : radius * percent / 100f;
    }

    /** Corner radius for an avatar of the given size that would otherwise be a circle. */
    public static float radius(float size) {
        return scale(size / 2f);
    }

    /**
     * Whether an image set on an ImageReceiver is a peer avatar that should follow the setting.
     * Peer photos carry a photoPeer; avatars without a photo are drawn by AvatarDrawable,
     * and premium emoji avatars by VectorAvatarThumbDrawable.
     */
    public static boolean isCircleAvatar(int currentAccount, Object parentObject, Drawable thumb,
                                         ImageLocation mediaLocation, ImageLocation imageLocation,
                                         ImageLocation thumbLocation) {
        final TLRPC.InputPeer peer = mediaLocation != null && mediaLocation.photoPeer != null
                ? mediaLocation.photoPeer
                : imageLocation != null && imageLocation.photoPeer != null
                ? imageLocation.photoPeer
                : thumbLocation != null ? thumbLocation.photoPeer : null;
        if (peer == null && !(thumb instanceof AvatarDrawable) && !(thumb instanceof VectorAvatarThumbDrawable)) {
            return false;
        }
        TLRPC.Chat chat = parentObject instanceof TLRPC.Chat ? (TLRPC.Chat) parentObject : null;
        if (chat == null && peer instanceof TLRPC.TL_inputPeerChannel) {
            chat = MessagesController.getInstance(currentAccount)
                    .getChat(((TLRPC.TL_inputPeerChannel) peer).channel_id);
        }
        return !keepsOwnShape(chat);
    }

    private static boolean keepsOwnShape(TLRPC.Chat chat) {
        return chat != null && (ChatObject.isForum(chat)
                || ChatObject.isMonoForum(chat)
                || ChatObject.isCommunity(chat));
    }
}

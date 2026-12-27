package org.telegram.novagram;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class NovagramAuditTest {

    private static byte[] hex(String value) {
        byte[] out = new byte[value.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    @Test
    public void curve25519MatchesRfc7748Vector() {
        byte[] scalar = hex("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4");
        byte[] point = hex("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c");
        byte[] expected = hex("c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552");
        assertArrayEquals(expected, Curve25519.scalarMult(scalar, point));
        assertNull(Curve25519.scalarMult(scalar, new byte[32]));
    }

    @Test
    public void curve25519DiffieHellmanMatchesAndRejectsInvalidKeys() {
        byte[] aPriv = new byte[32];
        byte[] bPriv = new byte[32];
        new SecureRandom().nextBytes(aPriv);
        new SecureRandom().nextBytes(bPriv);
        byte[] basePoint = new byte[32];
        basePoint[0] = 9;

        byte[] aPub = Curve25519.scalarMult(aPriv, basePoint);
        byte[] bPub = Curve25519.scalarMult(bPriv, basePoint);
        assertArrayEquals(
                Curve25519.scalarMult(aPriv, bPub),
                Curve25519.scalarMult(bPriv, aPub)
        );
        assertNull(Curve25519.scalarMult(null, basePoint));
        assertNull(Curve25519.scalarMult(new byte[31], basePoint));
        assertNull(Curve25519.scalarMult(aPriv, new byte[16]));
    }

    @Test
    public void emailSignupPhoneRoundTripAndLocaleRoot() {
        String encoded = EmailSignupPhone.encode("  Alice.Test+1@Example.COM ");
        assertTrue(encoded != null && encoded.startsWith(EmailSignupPhone.PREFIX));
        assertEquals("alice.test+1@example.com", EmailSignupPhone.decode(encoded));
        assertTrue(EmailSignupPhone.isEmailSignupPhone(encoded));
        assertFalse(EmailSignupPhone.isEmailSignupPhone("88812345678"));
        assertNull(EmailSignupPhone.encode("no-at-sign"));
    }

    @Test
    public void avatarCornersScalingAndClamping() {
        int prev = NovagramConfig.avatarCorners;
        try {
            NovagramConfig.avatarCorners = -10;
            assertTrue(NovagramAvatarCorners.isCustom());
            assertEquals(0f, NovagramAvatarCorners.radius(100f), 0.001f);

            NovagramConfig.avatarCorners = 50;
            assertTrue(NovagramAvatarCorners.isCustom());
            assertEquals(25f, NovagramAvatarCorners.radius(100f), 0.001f);

            NovagramConfig.avatarCorners = 150;
            assertFalse(NovagramAvatarCorners.isCustom());
            assertEquals(50f, NovagramAvatarCorners.radius(100f), 0.001f);
        } finally {
            NovagramConfig.avatarCorners = prev;
        }
    }

    @Test
    public void voiceFilterProcessesAllModesWithoutOverflow() {
        final int samples = 14400; // 300 ms @ 48 kHz (> 180 ms echo delay)
        byte[] original = new byte[samples * 2];
        ByteBuffer origBuf = ByteBuffer.wrap(original).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < samples; i++) {
            origBuf.putShort(i * 2, (short) (12000.0 * Math.sin(2.0 * Math.PI * 220.0 * i / 48000.0)));
        }

        NovagramVoiceFilter filter = new NovagramVoiceFilter();
        for (int mode = NovagramVoiceFilter.MODE_NORMAL; mode < NovagramVoiceFilter.MODE_COUNT; mode++) {
            byte[] copy = original.clone();
            ByteBuffer buf = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN);
            filter.reset();
            filter.process(buf, copy.length, mode);

            long diff = 0;
            long nonZero = 0;
            for (int i = 0; i < samples; i++) {
                short sOut = buf.getShort(i * 2);
                short sIn = origBuf.getShort(i * 2);
                diff += Math.abs(sOut - sIn);
                if (sOut != 0) nonZero++;
            }
            if (mode == NovagramVoiceFilter.MODE_NORMAL) {
                assertEquals(0, diff);
            } else {
                assertTrue("Mode " + mode + " left signal unchanged", diff > 0);
                assertTrue("Mode " + mode + " zeroed output", nonZero > samples / 4);
            }
        }
    }

    @Test
    public void reactionTagsRoundTripSearchAndSavedListMerge() {
        TLRPC.TL_reactionEmoji star = new TLRPC.TL_reactionEmoji();
        star.emoticon = "⭐";
        assertEquals("default:⭐", NovagramTags.reactionToKey(star));

        TLRPC.Reaction parsedStar = NovagramTags.keyToTLReaction("default:⭐");
        assertTrue(parsedStar instanceof TLRPC.TL_reactionEmoji);
        assertEquals("⭐", ((TLRPC.TL_reactionEmoji) parsedStar).emoticon);

        TLRPC.TL_reactionCustomEmoji custom = new TLRPC.TL_reactionCustomEmoji();
        custom.document_id = 5432198765L;
        assertEquals("5432198765", NovagramTags.reactionToKey(custom));
        TLRPC.Reaction parsedCustom = NovagramTags.keyToTLReaction("5432198765");
        assertTrue(parsedCustom instanceof TLRPC.TL_reactionCustomEmoji);
        assertEquals(5432198765L, ((TLRPC.TL_reactionCustomEmoji) parsedCustom).document_id);

        try {
            NovagramTags.setReactionTags(100L, Collections.singletonList("default:⭐"));
            NovagramTags.setReactionTags(200L, Arrays.asList("default:⭐", "5432198765"));

            List<Integer> starIds = NovagramTags.searchMsgIdsByReaction("default:⭐");
            assertEquals(Arrays.asList(200, 100), starIds);

            TLRPC.TL_messages_savedReactionsTags saved = new TLRPC.TL_messages_savedReactionsTags();
            TLRPC.TL_savedReactionTag existing = new TLRPC.TL_savedReactionTag();
            existing.reaction = star;
            existing.count = 1;
            saved.tags.add(existing);

            NovagramTags.mergeLocalTagsIntoSavedTagsList(0L, saved);
            assertEquals(2, saved.tags.size());
            assertEquals(2, saved.tags.get(0).count);
        } finally {
            NovagramTags.setReactionTags(100L, Collections.emptyList());
            NovagramTags.setReactionTags(200L, Collections.emptyList());
        }
    }

    @Test
    public void updaterCompareVersionsHandlesTestSuffixAndLegacyTags() {
        assertTrue(NovagramUpdater.compareVersions("13.4.6.2", "13.4.6.2t") > 0);
        assertTrue(NovagramUpdater.compareVersions("13.4.6.2t", "13.4.6.2") < 0);
        assertTrue(NovagramUpdater.compareVersions("13.4.6.2t", "13.4.6.1") > 0);
        assertTrue(NovagramUpdater.compareVersions("13.4.6.3", "13.4.6-ng2") > 0);
        assertTrue(NovagramUpdater.compareVersions("13.4.6.10", "13.4.6.2") > 0);
        assertEquals(0, NovagramUpdater.compareVersions("13.4.6.2", "13.4.6.2"));
        assertEquals(0, NovagramUpdater.compareVersions("13.4.6.2t", "13.4.6.2t"));
    }

    @Test
    public void updaterParseSha256ValidAndInvalid() {
        String validHash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String sums = "# comment\n"
                + validHash.toUpperCase(java.util.Locale.US) + "  *dist/NovaGram-13.4.6.3.apk\n"
                + "zzzz456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef  bad.apk\n"
                + "0123456789abcdef  short.apk\n";

        assertEquals(validHash, NovagramUpdater.parseSha256(sums, "NovaGram-13.4.6.3.apk"));
        assertNull(NovagramUpdater.parseSha256(sums, "missing.apk"));
        assertNull(NovagramUpdater.parseSha256(sums, "bad.apk"));
        assertNull(NovagramUpdater.parseSha256(sums, "short.apk"));
        assertNull(NovagramUpdater.parseSha256(null, "NovaGram-13.4.6.3.apk"));
        assertNull(NovagramUpdater.parseSha256(sums, null));
    }

    @Test
    public void syncCryptoPureJvmHelpersWork() throws Exception {
        byte[] encKey = NovagramSyncCrypto.deriveSyncEncKey("test-secret");
        byte[] authKey = NovagramSyncCrypto.deriveSyncAuthKey("test-secret");
        assertEquals(32, encKey.length);
        assertEquals(32, authKey.length);
        assertFalse(Arrays.equals(encKey, authKey));

        String nonce1 = NovagramSyncCrypto.makeSyncNonce();
        String nonce2 = NovagramSyncCrypto.makeSyncNonce();
        assertEquals(32, nonce1.length());
        assertNotEquals(nonce1, nonce2);

        byte[] aad = NovagramSyncCrypto.buildSyncAad("req", "post", "/api/sync", nonce1);
        assertEquals("req|POST|/api/sync|" + nonce1, new String(aad, java.nio.charset.StandardCharsets.UTF_8));

        String auth = NovagramSyncCrypto.buildSyncAuth("test-secret", "POST", "/api/sync", aad);
        String[] parts = auth.split(":", 2);
        assertEquals(2, parts.length);
        assertTrue(Long.parseLong(parts[0]) > 0L);
        assertEquals(64, parts[1].length());
    }
}

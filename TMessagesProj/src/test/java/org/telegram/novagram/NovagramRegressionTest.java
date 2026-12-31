package org.telegram.novagram;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class NovagramRegressionTest {

    @Test
    public void e2eeSendGuardRequiresStrictEnvelopePrefix() {
        String token = "AbCdEf0123456789AbCdEf0123456789AbCdEf0123456789AbCdEf0123456789"
                + "AbCdEf0123456789AbCdEf0123456789";
        assertTrue(token.length() >= 80);
        assertEquals(-1, token.indexOf(' '));

        assertTrue(NovagramE2EE.hasEncryptedPrefix(NovagramE2EE.MARKER + ":payload"));
        assertFalse(NovagramE2EE.hasEncryptedPrefix(token));
        assertFalse(NovagramE2EE.hasEncryptedPrefix(" plain text"));
        assertFalse(NovagramE2EE.hasEncryptedPrefix(null));

        // Legacy display heuristic still recognises old bare ciphertexts.
        assertTrue(NovagramE2EE.isEncrypted(token));
        assertTrue(NovagramE2EE.isEncrypted(NovagramE2EE.MARKER + ":payload"));
        assertFalse(NovagramE2EE.isEncrypted("short"));
        assertFalse(NovagramE2EE.isEncrypted("with space in token"));
        assertFalse(NovagramE2EE.isEncrypted(null));
    }

    @Test
    public void panguSpacesCjkAndKeepsUrlBoundaries() {
        assertEquals("hello", NovagramPangu.spacing("hello"));
        assertEquals("", NovagramPangu.spacing(""));
        assertNull(NovagramPangu.spacing(null));

        assertEquals("中文 abc", NovagramPangu.spacing("中文abc"));
        assertEquals("abc 中文", NovagramPangu.spacing("abc中文"));

        // Regressions: a URL next to CJK without a space used to swallow the CJK
        // characters on the URL side and emit no separating space.
        assertEquals("中文 https://example.com",
                NovagramPangu.spacing("中文https://example.com"));
        assertEquals("https://example.com 看看",
                NovagramPangu.spacing("https://example.com看看"));
        assertEquals("中文 https://example.com 看看",
                NovagramPangu.spacing("中文https://example.com看看"));
        assertEquals("中文 https://example.com 看看",
                NovagramPangu.spacing("中文 https://example.com 看看"));
        assertEquals("https://example.com/a?b=1 中文",
                NovagramPangu.spacing("https://example.com/a?b=1中文"));
    }

    @Test
    public void panguStripZalgoCapsCombiningMarks() {
        String input = "a" + "\u0301\u0301\u0301\u0301\u0301" + "b";
        assertEquals("a\u0301\u0301b", NovagramPangu.stripZalgo(input));
        assertEquals("plain", NovagramPangu.stripZalgo("plain"));
        assertNull(NovagramPangu.stripZalgo(null));
    }

    @Test
    public void maskedNamesSurviveIntegerMinHash() {
        long[] ids = {
                0L, 1L, -1L, 2147516416L, 0x80008000L, -2147483648L, Long.MIN_VALUE
        };
        for (long id : ids) {
            String user = NovagramConfig.getMaskedName(id, true, false);
            assertNotNull(user);
            assertTrue(user.contains(" #"));
            assertNotNull(NovagramConfig.getMaskedName(id, false, false));
            assertNotNull(NovagramConfig.getMaskedName(id, false, true));
            assertNotNull(NovagramConfig.getMaskedUsername(id));
        }
        assertEquals(
                NovagramConfig.getMaskedName(2147516416L, true, false),
                NovagramConfig.getMaskedName(2147516416L, true, false));
    }

    @Test
    public void bottomTabOrderNormalizationFillsKnownKeysOnce() {
        assertEquals("news,chats,contacts,settings,calls,profile",
                NovagramConfig.normalizeBottomTabOrder(null));
        assertEquals("profile,chats,news,contacts,settings,calls",
                NovagramConfig.normalizeBottomTabOrder(" profile, bogus, chats, profile "));
        assertEquals("news,chats,contacts,settings,calls,profile",
                NovagramConfig.normalizeBottomTabOrder(""));
    }

    @Test
    public void wirePeerIdRoundTripForChannelsAndUsers() {
        assertEquals(-123L, NovagramHistoryStore.fromWirePeerId(-1000000000123L));
        assertEquals(-123L, NovagramHistoryStore.fromWirePeerId(-123L));
        assertEquals(123L, NovagramHistoryStore.fromWirePeerId(123L));
        assertEquals(0L, NovagramHistoryStore.fromWirePeerId(0L));

        assertEquals(123L, NovagramHistoryStore.toWirePeerId(0, 123L));
        assertEquals(0L, NovagramHistoryStore.toWirePeerId(0, 0L));
        assertEquals(-1000000000005L,
                NovagramHistoryStore.toWirePeerId(0, -1000000000005L));
    }

    @Test
    public void syncAuthVerifiesAndRejectsTamperingOrReplay() throws Exception {
        String secret = "test-secret";
        String path = "/api/sync";
        byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        String auth = NovagramSyncCrypto.buildSyncAuth(secret, "POST", path, body);

        assertTrue(NovagramSyncCrypto.verifySyncAuth(secret, "post", path, body, auth));
        // Replay of the same signed request is rejected.
        assertFalse(NovagramSyncCrypto.verifySyncAuth(secret, "post", path, body, auth));

        String auth2 = NovagramSyncCrypto.buildSyncAuth(secret, "POST", path, body);
        assertFalse(NovagramSyncCrypto.verifySyncAuth(
                secret, "POST", path, "{\"a\":2}".getBytes(StandardCharsets.UTF_8), auth2));
        assertFalse(NovagramSyncCrypto.verifySyncAuth(
                "other-secret", "POST", path, body, auth2));
        assertFalse(NovagramSyncCrypto.verifySyncAuth(
                secret, "POST", path, body, auth2 + "0"));
        assertFalse(NovagramSyncCrypto.verifySyncAuth(
                secret, "POST", path, body, null));
        assertFalse(NovagramSyncCrypto.verifySyncAuth(
                null, "POST", path, body, auth2));

        String expired = (System.currentTimeMillis() - 10 * 60_000L) + ":abcdef";
        assertFalse(NovagramSyncCrypto.verifySyncAuth(secret, "POST", path, body, expired));
    }

    @Test
    public void proxyValidationHelpers() {
        assertTrue(NovagramProxyHelper.isValidPort(1));
        assertTrue(NovagramProxyHelper.isValidPort(65535));
        assertFalse(NovagramProxyHelper.isValidPort(0));
        assertFalse(NovagramProxyHelper.isValidPort(65536));

        assertTrue(NovagramProxyHelper.isValidMtprotoSecret(
                "dd0123456789abcdef0123456789abcdef"));
        assertFalse(NovagramProxyHelper.isValidMtprotoSecret("short"));
        assertFalse(NovagramProxyHelper.isValidMtprotoSecret("   "));
        assertFalse(NovagramProxyHelper.isValidMtprotoSecret(null));
        assertTrue(NovagramProxyHelper.isValidMtprotoSecret(
                "  AbCdEf0123456789AbCdEf  "));
    }
}

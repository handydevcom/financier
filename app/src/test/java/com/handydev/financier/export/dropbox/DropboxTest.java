package com.handydev.financier.export.dropbox;

import android.content.Context;
import android.content.ContextWrapper;

import com.dropbox.core.DbxRequestConfig;
import com.dropbox.core.oauth.DbxCredential;
import com.handydev.financier.R;
import com.handydev.financier.export.ImportExportException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class DropboxTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void appKey_isConfiguredAndNonBlank_forPkceAuthentication() {
        // Arrange
        String configuredKey = Dropbox.APP_KEY;

        // Act
        boolean isBlank = configuredKey == null || configuredKey.trim().isEmpty();

        // Assert
        assertNotNull(configuredKey);
        assertFalse(isBlank);
    }

    @Test
    public void startAuth_invokesPkceStarterWithAppKeyAndClientIdentifier() {
        // Arrange
        Context fakeContext = new ContextWrapper(null);
        AtomicReference<String> capturedAppKey = new AtomicReference<>();
        AtomicReference<DbxRequestConfig> capturedConfig = new AtomicReference<>();
        InMemoryTokenStore tokenStore = new InMemoryTokenStore(null);

        Dropbox dropbox = new Dropbox(
                fakeContext,
                (ctx, appKey, requestConfig) -> {
                    capturedAppKey.set(appKey);
                    capturedConfig.set(requestConfig);
                },
                () -> null,
                tokenStore,
                null
        );

        // Act
        dropbox.startAuth();

        // Assert
        assertEquals(Dropbox.APP_KEY, capturedAppKey.get());
        assertNotNull(capturedConfig.get());
        assertEquals("Financier", capturedConfig.get().getClientIdentifier());
    }

    @Test
    public void completeAuth_serializesFullCredentialJsonAndRestoresLongRefreshToken_whenPkceSucceeds() {
        // Arrange
        InMemoryTokenStore tokenStore = new InMemoryTokenStore(null);
        String longRefreshToken = "M_0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        assertTrue(longRefreshToken.length() > 50);

        DbxCredential pkceCredential = new DbxCredential(
                "sl.short-lived-access-token-abc",
                1700000000000L,
                longRefreshToken,
                Dropbox.APP_KEY
        );
        Dropbox dropbox = new Dropbox(
                new ContextWrapper(null),
                (ctx, appKey, config) -> {},
                () -> pkceCredential,
                tokenStore,
                null
        );

        // Act
        dropbox.startAuth();
        dropbox.completeAuth();
        String storedJson = tokenStore.getToken();
        DbxCredential restored = Dropbox.buildCredentialFromToken(storedJson);

        // Assert
        assertNotNull(storedJson);
        assertTrue(storedJson.trim().startsWith("{"));
        assertNotNull(restored);
        assertEquals(longRefreshToken, restored.getRefreshToken());
        assertEquals("sl.short-lived-access-token-abc", restored.getAccessToken());
        assertEquals(Long.valueOf(1700000000000L), restored.getExpiresAt());
        assertEquals(Dropbox.APP_KEY, restored.getAppKey());
    }

    @Test
    public void completeAuth_fallsBackToAccessToken_whenRefreshTokenIsNullBoundary() {
        // Arrange
        InMemoryTokenStore tokenStore = new InMemoryTokenStore(null);
        DbxCredential accessOnlyCredential = new DbxCredential(
                "legacy-only-access-token",
                -1L,
                null,
                Dropbox.APP_KEY
        );
        Dropbox dropbox = new Dropbox(
                new ContextWrapper(null),
                (ctx, appKey, config) -> {},
                () -> accessOnlyCredential,
                tokenStore,
                null
        );

        // Act
        dropbox.startAuth();
        dropbox.completeAuth();

        // Assert
        assertEquals("legacy-only-access-token", tokenStore.getToken());
    }

    @Test
    public void completeAuth_doesNotOverwriteStoredToken_whenStartAuthWasNotCalledBoundary() {
        // Arrange
        InMemoryTokenStore tokenStore = new InMemoryTokenStore("existing-valid-token");
        AtomicInteger saveCount = new AtomicInteger(0);
        DbxCredential strayCredential = new DbxCredential(
                "stray-access",
                1700000000L,
                "stray-refresh",
                Dropbox.APP_KEY
        );
        Dropbox dropbox = new Dropbox(
                new ContextWrapper(null),
                (ctx, appKey, config) -> {},
                () -> strayCredential,
                new Dropbox.TokenStore() {
                    @Override
                    public String getToken() {
                        return tokenStore.getToken();
                    }

                    @Override
                    public void saveToken(String token) {
                        saveCount.incrementAndGet();
                        tokenStore.saveToken(token);
                    }

                    @Override
                    public void removeToken() {
                        tokenStore.removeToken();
                    }
                },
                null
        );

        // Act
        dropbox.completeAuth();

        // Assert
        assertEquals(0, saveCount.get());
        assertEquals("existing-valid-token", tokenStore.getToken());
    }

    @Test
    public void buildCredentialFromToken_wrapsLegacyPlainAccessTokenWithoutExpiration_whenStoredStringIsNotJson() {
        // Arrange
        String legacyLongLivedAccessToken = "legacy_access_token_0123456789012345678901234567890123456789";

        // Act
        DbxCredential legacyCredential = Dropbox.buildCredentialFromToken(legacyLongLivedAccessToken);

        // Assert
        assertNotNull(legacyCredential);
        assertEquals(legacyLongLivedAccessToken, legacyCredential.getAccessToken());
        assertNull(legacyCredential.getRefreshToken());
        assertNull(legacyCredential.getExpiresAt());
    }

    @Test
    public void buildCredentialFromToken_returnsNull_whenStoredValueIsBlankOrCorruptedJsonBoundary() {
        // Arrange & Act
        DbxCredential fromNull = Dropbox.buildCredentialFromToken(null);
        DbxCredential fromBlank = Dropbox.buildCredentialFromToken("   ");
        DbxCredential fromCorruptedJson = Dropbox.buildCredentialFromToken("{corrupted-json");

        // Assert
        assertNull(fromNull);
        assertNull(fromBlank);
        assertNull(fromCorruptedJson);
    }

    @Test
    public void uploadFile_throwsImportExportAuthError_whenNoTokenOrCorruptedJsonIsStored() throws Exception {
        // Arrange
        File backupFile = tempFolder.newFile("unauthenticated.backup");
        Dropbox unauthDropbox = new Dropbox(
                new ContextWrapper(null),
                (ctx, appKey, config) -> {},
                () -> null,
                new InMemoryTokenStore(null),
                null
        );
        Dropbox corruptedJsonDropbox = new Dropbox(
                new ContextWrapper(null),
                (ctx, appKey, config) -> {},
                () -> null,
                new InMemoryTokenStore("{broken-credential-json"),
                null
        );

        // Act & Assert
        try {
            unauthDropbox.uploadFile(backupFile);
            fail("Expected ImportExportException when unauthenticated");
        } catch (ImportExportException expected) {
            assertEquals(R.string.dropbox_auth_error, expected.errorResId);
        }

        try {
            corruptedJsonDropbox.uploadFile(backupFile);
            fail("Expected ImportExportException when stored credential JSON is corrupted");
        } catch (ImportExportException expected) {
            assertEquals(R.string.dropbox_auth_error, expected.errorResId);
        }
    }

    private static class InMemoryTokenStore implements Dropbox.TokenStore {
        private String token;

        InMemoryTokenStore(String initialToken) {
            this.token = initialToken;
        }

        @Override
        public String getToken() {
            return token;
        }

        @Override
        public void saveToken(String token) {
            this.token = token;
        }

        @Override
        public void removeToken() {
            this.token = null;
        }
    }
}

package com.liskovsoft.smartyoutubetv2.common.updater;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class UpdateVerifierTest {
    private static final String TEST_PACKAGE = "org.smarttube.stable";
    private static final int INSTALLED_VERSION = 24970061;
    private static final int UPDATE_VERSION = 24970062;
    private static final Signature CERT_A = new Signature("cert-a".getBytes(StandardCharsets.UTF_8));
    private static final Signature CERT_B = new Signature("cert-b".getBytes(StandardCharsets.UTF_8));

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void verifiesMatchingSha256AndRejectsMismatch() throws Exception {
        File file = tempFolder.newFile("sample.apk");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("smarttube-pretty-apk-payload".getBytes(StandardCharsets.UTF_8));
        }

        String digest = UpdateVerifier.computeSha256(file);
        assertEquals(64, digest.length());
        assertTrue(UpdateVerifier.verifySha256(file, digest));
        assertTrue(UpdateVerifier.verifySha256(file, digest.toUpperCase()));
        assertFalse(UpdateVerifier.verifySha256(
                file,
                "0000000000000000000000000000000000000000000000000000000000000000"
        ));
    }

    @Test
    public void verifySigningCertsFailsClosedOnEmptyOrMismatch() throws Exception {
        UpdateVerifier.verifySigningCerts(
                Collections.singleton("certA"),
                Collections.singleton("certA")
        );

        try {
            UpdateVerifier.verifySigningCerts(Collections.singleton("certA"), Collections.emptySet());
            fail("Expected VerificationException for empty archive certs");
        } catch (UpdateVerifier.VerificationException expected) {
            // ok
        }

        try {
            UpdateVerifier.verifySigningCerts(Collections.emptySet(), Collections.singleton("certA"));
            fail("Expected VerificationException for empty installed certs");
        } catch (UpdateVerifier.VerificationException expected) {
            // ok
        }

        try {
            UpdateVerifier.verifySigningCerts(Collections.singleton("certA"), Collections.singleton("certB"));
            fail("Expected VerificationException for mismatched certs");
        } catch (UpdateVerifier.VerificationException expected) {
            // ok
        }

        try {
            UpdateVerifier.verifySigningCerts(
                    new HashSet<>(Arrays.asList("certA", "certB")),
                    new HashSet<>(Arrays.asList("certA", "certC"))
            );
            fail("Expected VerificationException for mismatched multi-signer sets");
        } catch (UpdateVerifier.VerificationException expected) {
            // ok
        }
    }

    @Test
    @Config(sdk = 28)
    public void archiveLookupRequestsBothFlagsAndHandlesAospMissingSigningInfoOnApi28() throws Exception {
        assertAospArchiveBugHandled();
    }

    @Test
    @Config(sdk = 33)
    public void archiveLookupRequestsBothFlagsAndHandlesAospMissingSigningInfoOnApi33() throws Exception {
        assertAospArchiveBugHandled();
    }

    @Test
    public void archiveLookupFallsBackToLegacySignaturesWhenCombinedFlagsReturnNull() throws Exception {
        File apkFile = tempFolder.newFile("combined-null.apk");
        List<Integer> archiveFlags = new ArrayList<>();
        int combined = PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES;

        UpdateVerifier.verifyApkMetadataAndSignature(
                TEST_PACKAGE,
                apkFile,
                INSTALLED_VERSION,
                UPDATE_VERSION,
                new UpdateVerifier.PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        archiveFlags.add(flags);
                        if (flags == combined) {
                            return null;
                        }
                        if (flags == PackageManager.GET_SIGNATURES) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_A);
                        }
                        return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                    }
                }
        );

        assertEquals(Arrays.asList(combined, PackageManager.GET_SIGNATURES), archiveFlags);
    }

    @Test
    public void archiveLookupFallsBackToLegacySignaturesWhenCombinedFlagsReturnEmptyCerts() throws Exception {
        File apkFile = tempFolder.newFile("combined-empty.apk");
        List<Integer> archiveFlags = new ArrayList<>();
        int combined = PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES;

        UpdateVerifier.verifyApkMetadataAndSignature(
                TEST_PACKAGE,
                apkFile,
                INSTALLED_VERSION,
                UPDATE_VERSION,
                new UpdateVerifier.PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        archiveFlags.add(flags);
                        if (flags == PackageManager.GET_SIGNATURES) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_A);
                        }
                        return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                    }
                }
        );

        assertEquals(Arrays.asList(combined, PackageManager.GET_SIGNATURES), archiveFlags);
    }

    @Test
    public void installedLookupFallsBackToLegacySignaturesWhenSigningInfoIsEmpty() throws Exception {
        File apkFile = tempFolder.newFile("installed-fallback.apk");
        List<Integer> installedFlags = new ArrayList<>();

        UpdateVerifier.verifyApkMetadataAndSignature(
                TEST_PACKAGE,
                apkFile,
                INSTALLED_VERSION,
                UPDATE_VERSION,
                new UpdateVerifier.PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_A);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        installedFlags.add(flags);
                        if (flags == PackageManager.GET_SIGNATURES) {
                            return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                        }
                        return newPackageInfo(packageName, INSTALLED_VERSION);
                    }
                }
        );

        assertEquals(
                Arrays.asList(PackageManager.GET_SIGNING_CERTIFICATES, PackageManager.GET_SIGNATURES),
                installedFlags
        );
    }

    @Test
    public void verifyApkMetadataAndSignatureFailsClosedWhenUnsigned() throws Exception {
        File apkFile = tempFolder.newFile("unsigned.apk");
        try {
            UpdateVerifier.verifyApkMetadataAndSignature(
                    TEST_PACKAGE,
                    apkFile,
                    INSTALLED_VERSION,
                    UPDATE_VERSION,
                    new UpdateVerifier.PackageInfoSource() {
                        @Override
                        public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION);
                        }

                        @Override
                        public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                            return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                        }
                    }
            );
            fail("Expected VerificationException for unsigned archive");
        } catch (UpdateVerifier.VerificationException expected) {
            assertEquals("APK signing certificate could not be verified", expected.getMessage());
        }
    }

    @Test
    public void verifyApkMetadataAndSignatureFailsClosedOnMismatchedCert() throws Exception {
        File apkFile = tempFolder.newFile("mismatched.apk");
        try {
            UpdateVerifier.verifyApkMetadataAndSignature(
                    TEST_PACKAGE,
                    apkFile,
                    INSTALLED_VERSION,
                    UPDATE_VERSION,
                    new UpdateVerifier.PackageInfoSource() {
                        @Override
                        public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_B);
                        }

                        @Override
                        public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                            return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                        }
                    }
            );
            fail("Expected VerificationException for mismatched certificate");
        } catch (UpdateVerifier.VerificationException expected) {
            assertTrue(
                    "Unexpected message: " + expected.getMessage(),
                    expected.getMessage().contains("Signing certificate does not match")
            );
        }
    }

    @Test
    @Config(sdk = 27)
    public void preApi28UsesOnlyGetSignaturesForArchiveAndInstalled() throws Exception {
        File apkFile = tempFolder.newFile("api27.apk");
        List<Integer> archiveFlags = new ArrayList<>();
        List<Integer> installedFlags = new ArrayList<>();

        UpdateVerifier.verifyApkMetadataAndSignature(
                TEST_PACKAGE,
                apkFile,
                INSTALLED_VERSION,
                UPDATE_VERSION,
                new UpdateVerifier.PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        archiveFlags.add(flags);
                        return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_A);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        installedFlags.add(flags);
                        return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                    }
                }
        );

        assertEquals(Collections.singletonList(PackageManager.GET_SIGNATURES), archiveFlags);
        assertEquals(Collections.singletonList(PackageManager.GET_SIGNATURES), installedFlags);

        try {
            UpdateVerifier.verifyApkMetadataAndSignature(
                    TEST_PACKAGE,
                    apkFile,
                    INSTALLED_VERSION,
                    UPDATE_VERSION,
                    new UpdateVerifier.PackageInfoSource() {
                        @Override
                        public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_B);
                        }

                        @Override
                        public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                            return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                        }
                    }
            );
            fail("Expected VerificationException for mismatched certificate on API 27");
        } catch (UpdateVerifier.VerificationException expected) {
            assertTrue(
                    "Unexpected message: " + expected.getMessage(),
                    expected.getMessage().contains("Signing certificate does not match")
            );
        }
    }

    @Test
    public void verifyDownloadedApkEndToEndWithShadowPackageManager() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        String packageName = context.getPackageName();
        File apkFile = tempFolder.newFile("update.apk");
        try (FileOutputStream out = new FileOutputStream(apkFile)) {
            out.write("smarttube-pretty-end-to-end-apk".getBytes(StandardCharsets.UTF_8));
        }
        String sha256 = UpdateVerifier.computeSha256(apkFile);

        ShadowPackageManager shadowPm = Shadows.shadowOf(context.getPackageManager());
        PackageInfo installedInfo = newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
        PackageInfo archiveInfo = newPackageInfo(packageName, UPDATE_VERSION, CERT_A);
        shadowPm.installPackage(installedInfo);
        shadowPm.setPackageArchiveInfo(apkFile.getAbsolutePath(), archiveInfo);

        UpdateVerifier.verifyDownloadedApk(context, apkFile, sha256, INSTALLED_VERSION, UPDATE_VERSION);
    }

    private void assertAospArchiveBugHandled() throws Exception {
        File apkFile = tempFolder.newFile("aosp-bug.apk");
        List<Integer> archiveFlags = new ArrayList<>();
        List<Integer> installedFlags = new ArrayList<>();

        UpdateVerifier.verifyApkMetadataAndSignature(
                TEST_PACKAGE,
                apkFile,
                INSTALLED_VERSION,
                UPDATE_VERSION,
                new UpdateVerifier.PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        archiveFlags.add(flags);
                        if ((flags & PackageManager.GET_SIGNATURES) != 0) {
                            return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION, CERT_A);
                        }
                        return newPackageInfo(TEST_PACKAGE, UPDATE_VERSION);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        installedFlags.add(flags);
                        return newPackageInfo(packageName, INSTALLED_VERSION, CERT_A);
                    }
                }
        );

        assertEquals(
                Collections.singletonList(PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES),
                archiveFlags
        );
        assertEquals(Collections.singletonList(PackageManager.GET_SIGNING_CERTIFICATES), installedFlags);
    }

    @SuppressWarnings("deprecation")
    private static PackageInfo newPackageInfo(String packageName, int versionCode, Signature... signatures) {
        PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.versionCode = versionCode;
        if (signatures != null && signatures.length > 0) {
            info.signatures = signatures;
        }
        return info;
    }
}

package com.liskovsoft.smartyoutubetv2.common.updater;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Verifies SHA-256 digests and APK package/signing certificate compatibility before installation.
 */
public final class UpdateVerifier {
    private static final int BUFFER_SIZE = 64 * 1024;

    private UpdateVerifier() {}

    public static final class VerificationException extends Exception {
        public VerificationException(String message) {
            super(message);
        }

        public VerificationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static String computeSha256(File file) throws IOException {
        MessageDigest digest = newSha256Digest();
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = new FileInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    public static boolean verifySha256(File file, String expectedHex) throws IOException {
        if (file == null || !file.isFile() || !UpdateManifest.isValidSha256(expectedHex)) {
            return false;
        }
        String actualHex = computeSha256(file);
        byte[] actualBytes = hexToBytes(actualHex);
        byte[] expectedBytes = hexToBytes(expectedHex.trim().toLowerCase(Locale.US));
        return MessageDigest.isEqual(actualBytes, expectedBytes);
    }

    public static void verifyDownloadedApk(
            Context context,
            File apkFile,
            String expectedSha256,
            long installedVersionCode) throws VerificationException {
        verifyDownloadedApk(context, apkFile, expectedSha256, installedVersionCode, -1L);
    }

    public static void verifyDownloadedApk(
            Context context,
            File apkFile,
            String expectedSha256,
            long installedVersionCode,
            long expectedVersionCode) throws VerificationException {
        if (apkFile == null || !apkFile.isFile() || apkFile.length() <= 0) {
            throw new VerificationException("Downloaded APK file is missing or empty");
        }

        try {
            if (!verifySha256(apkFile, expectedSha256)) {
                throw new VerificationException("SHA-256 checksum mismatch");
            }
        } catch (IOException e) {
            throw new VerificationException("Failed to compute APK SHA-256", e);
        }

        verifyApkMetadataAndSignature(context, apkFile, installedVersionCode, expectedVersionCode);
    }

    interface PackageInfoSource {
        PackageInfo getArchivePackageInfo(String apkPath, int flags);
        PackageInfo getInstalledPackageInfo(String packageName, int flags);
    }

    private static void verifyApkMetadataAndSignature(
            Context context,
            File apkFile,
            long installedVersionCode,
            long expectedVersionCode) throws VerificationException {
        final PackageManager pm = context.getPackageManager();
        verifyApkMetadataAndSignature(
                context.getPackageName(),
                apkFile,
                installedVersionCode,
                expectedVersionCode,
                new PackageInfoSource() {
                    @Override
                    public PackageInfo getArchivePackageInfo(String apkPath, int flags) {
                        return pm.getPackageArchiveInfo(apkPath, flags);
                    }

                    @Override
                    public PackageInfo getInstalledPackageInfo(String packageName, int flags) {
                        return UpdateVerifier.getInstalledPackageInfo(pm, packageName, flags);
                    }
                }
        );
    }

    static void verifyApkMetadataAndSignature(
            String packageName,
            File apkFile,
            long installedVersionCode,
            long expectedVersionCode,
            PackageInfoSource source) throws VerificationException {
        String apkPath = apkFile.getAbsolutePath();
        PackageInfo archiveInfo = readArchivePackageInfo(source, apkPath);
        if (archiveInfo == null) {
            throw new VerificationException("Downloaded file is not a valid Android APK");
        }

        if (!packageName.equals(archiveInfo.packageName)) {
            throw new VerificationException(
                    "Package ID mismatch: expected " + packageName + ", got " + archiveInfo.packageName);
        }

        long archiveVersionCode = getVersionCode(archiveInfo);
        if (installedVersionCode > 0 && archiveVersionCode < installedVersionCode) {
            throw new VerificationException(
                    "APK versionCode (" + archiveVersionCode + ") is older than installed (" + installedVersionCode + ")");
        }
        if (expectedVersionCode > 0 && archiveVersionCode != expectedVersionCode) {
            throw new VerificationException(
                    "APK versionCode (" + archiveVersionCode + ") does not match manifest (" + expectedVersionCode + ")");
        }

        Set<String> installedCerts = readInstalledSigningCertDigests(source, packageName);
        Set<String> archiveCerts = readArchiveSigningCertDigests(source, apkPath, archiveInfo);

        verifySigningCerts(installedCerts, archiveCerts);
    }

    @SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    private static PackageInfo readArchivePackageInfo(PackageInfoSource source, String apkPath) {
        if (Build.VERSION.SDK_INT >= 28) {
            int combinedFlags = PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES;
            PackageInfo info = source.getArchivePackageInfo(apkPath, combinedFlags);
            if (info != null) {
                return info;
            }
            info = source.getArchivePackageInfo(apkPath, PackageManager.GET_SIGNATURES);
            if (info != null) {
                return info;
            }
            return source.getArchivePackageInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES);
        }
        return source.getArchivePackageInfo(apkPath, PackageManager.GET_SIGNATURES);
    }

    @SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    private static Set<String> readArchiveSigningCertDigests(
            PackageInfoSource source,
            String apkPath,
            PackageInfo archiveInfo) {
        Set<String> certs = getSigningCertDigests(archiveInfo);
        if (!certs.isEmpty() || Build.VERSION.SDK_INT < 28) {
            return certs;
        }
        certs = getSigningCertDigests(source.getArchivePackageInfo(apkPath, PackageManager.GET_SIGNATURES));
        if (!certs.isEmpty()) {
            return certs;
        }
        return getSigningCertDigests(source.getArchivePackageInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES));
    }

    @SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    private static Set<String> readInstalledSigningCertDigests(
            PackageInfoSource source,
            String packageName) {
        if (Build.VERSION.SDK_INT >= 28) {
            Set<String> certs = getSigningCertDigests(
                    source.getInstalledPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES));
            if (!certs.isEmpty()) {
                return certs;
            }
        }
        return getSigningCertDigests(source.getInstalledPackageInfo(packageName, PackageManager.GET_SIGNATURES));
    }

    static void verifySigningCerts(Set<String> installedCerts, Set<String> archiveCerts)
            throws VerificationException {
        if (installedCerts == null || installedCerts.isEmpty()) {
            throw new VerificationException("Installed app signing certificate could not be read");
        }
        if (archiveCerts == null || archiveCerts.isEmpty()) {
            throw new VerificationException("APK signing certificate could not be verified");
        }

        if (!installedCerts.equals(archiveCerts)) {
            boolean rotatedMatch = false;
            if (installedCerts.size() == 1 || archiveCerts.size() == 1) {
                for (String cert : archiveCerts) {
                    if (installedCerts.contains(cert)) {
                        rotatedMatch = true;
                        break;
                    }
                }
            }
            if (!rotatedMatch) {
                throw new VerificationException(
                        "Signing certificate does not match the installed app. Uninstall the previous build once to switch signing keys.");
            }
        }
    }

    @SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    private static PackageInfo getInstalledPackageInfo(PackageManager pm, String packageName, int flags) {
        try {
            return pm.getPackageInfo(packageName, flags);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    public static long getInstalledVersionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return getVersionCode(info);
        } catch (PackageManager.NameNotFoundException e) {
            return -1L;
        }
    }

    public static String getInstalledVersionName(Context context) {
        if (context == null) {
            return null;
        }
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info != null ? info.versionName : null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static long getVersionCode(PackageInfo info) {
        if (info == null) {
            return -1L;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            return info.getLongVersionCode();
        }
        return info.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static Set<String> getSigningCertDigests(PackageInfo info) {
        Set<String> digests = new HashSet<>();
        if (info == null) {
            return digests;
        }

        Signature[] signatures = null;
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            SigningInfo signingInfo = info.signingInfo;
            signatures = signingInfo.hasMultipleSigners()
                    ? signingInfo.getApkContentsSigners()
                    : signingInfo.getSigningCertificateHistory();
            if (signatures == null || signatures.length == 0) {
                signatures = signingInfo.getApkContentsSigners();
            }
        }
        if (signatures == null || signatures.length == 0) {
            signatures = info.signatures;
        }
        if (signatures == null) {
            return digests;
        }

        for (Signature signature : signatures) {
            if (signature != null) {
                MessageDigest md = newSha256Digest();
                digests.add(toHex(md.digest(signature.toByteArray())));
            }
        }
        return digests;
    }

    private static MessageDigest newSha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return out;
    }
}

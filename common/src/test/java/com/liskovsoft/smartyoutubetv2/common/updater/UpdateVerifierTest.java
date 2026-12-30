package com.liskovsoft.smartyoutubetv2.common.updater;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class UpdateVerifierTest {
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
}

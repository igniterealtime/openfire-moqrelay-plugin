/*
 * Copyright (C) 2025 Ignite Realtime Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.igniterealtime.openfire.plugins.moqrelay;

import org.jivesoftware.openfire.XMPPServer;
import org.jivesoftware.util.JiveGlobals;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.security.Key;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.Base64;

public class MoQCertExtractor {
    private static final Logger Log = LoggerFactory.getLogger(MoQCertExtractor.class);	

    public static void exportCertsForMoq(File outputDirectory) throws Exception {
        // 1. Resolve Openfire's active keystore locations & password configs
        String keystorePath = JiveGlobals.getProperty("xmpp.socket.ssl.keystore", "resources/security/keystore");
        String storePassword = JiveGlobals.getProperty("xmpp.socket.ssl.keypass", "changeit"); // Openfire's default pass
        String storeType = JiveGlobals.getProperty("xmpp.socket.ssl.storeType", "PKCS12"); // JKS or PKCS12
       
		File openfireHome = JiveGlobals.getHomePath().toFile();		
        File keystoreFile = new File(openfireHome, keystorePath);

        // 2. Load the Openfire KeyStore
        KeyStore keyStore = KeyStore.getInstance(storeType);
        try (FileInputStream fis = new FileInputStream(keystoreFile)) {
            keyStore.load(fis, storePassword.toCharArray());
        }

        // 3. Resolve the active domain alias (Usually the XMPP domain name, or 'rsa'/'dsa')
        // In most environments, you can iterate or pull your domain alias directly
        String alias = keyStore.aliases().nextElement(); 

        // 4. Extract Private Key -> Convert to PEM
        Key privateKey = keyStore.getKey(alias, storePassword.toCharArray());
        if (privateKey == null) throw new RuntimeException("Private key entry missing for alias: " + alias);
        
        File keyPemFile = new File(outputDirectory, "key.pem");
        try (FileWriter writer = new FileWriter(keyPemFile)) {
            writer.write("-----BEGIN PRIVATE KEY-----\n");
            writer.write(convertToChunks(Base64.getMimeEncoder().encodeToString(privateKey.getEncoded())));
            writer.write("\n-----END PRIVATE KEY-----\n");
        }

        // 5. Extract Certificate Chain -> Convert to PEM
        Certificate[] chain = keyStore.getCertificateChain(alias);
        if (chain == null || chain.length == 0) throw new RuntimeException("Certificate chain missing.");

        File certPemFile = new File(outputDirectory, "cert.pem");
        try (FileWriter writer = new FileWriter(certPemFile)) {
            for (Certificate cert : chain) {
                writer.write("-----BEGIN CERTIFICATE-----\n");
                writer.write(convertToChunks(Base64.getMimeEncoder().encodeToString(cert.getEncoded())));
                writer.write("\n-----END CERTIFICATE-----\n");
            }
        }
        
        Log.info("MoQ PEM Credentials successfully sync'd to: " + outputDirectory.getAbsolutePath());
    }

    private static String convertToChunks(String base64Str) {
        // Formats base64 to 64 character lines to meet strict standard PEM rules
        return base64Str.replaceAll("(.{64})", "$1\n").trim();
    }
}

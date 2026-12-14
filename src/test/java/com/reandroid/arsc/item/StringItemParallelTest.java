/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reandroid.arsc.item;

import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class StringItemParallelTest {

    private static final int THREADS = 8;
    private static final int READS = 400;
    private static final int PERMISSIONS = 100;

    @Test
    public void testUtf8() throws Exception {
        readInParallel(manifest(true, "name_\u00e9\u4e2d"), "name_\u00e9\u4e2d");
    }
    @Test
    public void testUtf16() throws Exception {
        readInParallel(manifest(false, "name_\u00e9\u4e2d"), "name_\u00e9\u4e2d");
    }
    // Aapt writes a supplementary character as two 3 byte surrogates, which ARSCLib only reads.
    // Two characters of the same size hold their place until the bytes are written over
    @Test
    public void testThreeByteSurrogates() throws Exception {
        byte[] bytes = manifest(true, "name_\u4e2d\u4e2d");
        byte[] placeholder = "\u4e2d\u4e2d".getBytes(StandardCharsets.UTF_8);
        byte[] surrogates = {(byte) 0xED, (byte) 0xA0, (byte) 0xBD, (byte) 0xED, (byte) 0xB8, (byte) 0x80};
        int replaced = 0;
        for (int i = 0; i <= bytes.length - placeholder.length; i++) {
            if (Arrays.equals(placeholder, Arrays.copyOfRange(bytes, i, i + placeholder.length))) {
                System.arraycopy(surrogates, 0, bytes, i, surrogates.length);
                replaced++;
            }
        }
        Assert.assertEquals(PERMISSIONS, replaced);
        readInParallel(bytes, "name_\ud83d\ude00");
    }

    private byte[] manifest(boolean utf8, String prefix) {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.getStringPool().setUtf8(utf8);
        manifest.setPackageName("com.example.app");
        for (int i = 0; i < PERMISSIONS; i++) {
            manifest.addUsesPermission(prefix + i);
        }
        manifest.refresh();
        return manifest.getBytes();
    }

    private void readInParallel(byte[] bytes, String prefix) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<List<String>>> results = new ArrayList<>();
            for (int i = 0; i < READS; i++) {
                results.add(executor.submit(() -> AndroidManifestBlock
                        .load(new ByteArrayInputStream(bytes)).getUsesPermissions()));
            }
            for (Future<List<String>> result : results) {
                List<String> permissions = result.get();
                Assert.assertEquals(PERMISSIONS, permissions.size());
                for (int i = 0; i < PERMISSIONS; i++) {
                    Assert.assertTrue(permissions.contains(prefix + i));
                }
            }
        } finally {
            executor.shutdownNow();
        }
    }
}

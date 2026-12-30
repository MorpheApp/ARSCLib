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
package com.reandroid.archive;

import com.reandroid.common.FileChannelInputStream;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ArchiveFileReadTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private final Map<String, byte[]> contents = new LinkedHashMap<>();
    private File file;

    @Before
    public void createArchive() throws IOException {
        Random random = new Random(1);
        for (int size : new int[]{0, 3, 8, 600, 5000, 300_000}) {
            for (int kind = 0; kind < 4; kind++) {
                byte[] bytes = new byte[size];
                random.nextBytes(bytes);
                // Half of the entries compress well
                if (kind % 2 == 1) {
                    for (int i = 0; i < size; i++) {
                        bytes[i] = (byte) ('a' + (bytes[i] & 7));
                    }
                }
                contents.put((kind < 2 ? "stored_" : "deflated_") + size + "_" + kind, bytes);
            }
        }
        file = folder.newFile("test.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            for (Map.Entry<String, byte[]> entry : contents.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                if (entry.getKey().startsWith("stored")) {
                    CRC32 crc = new CRC32();
                    crc.update(entry.getValue());
                    zipEntry.setMethod(ZipEntry.STORED);
                    zipEntry.setSize(entry.getValue().length);
                    zipEntry.setCrc(crc.getValue());
                }
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    @Test
    public void readsFirstBytesOfEntries() throws IOException {
        try (ArchiveFile archive = new ArchiveFile(file)) {
            for (InputSource source : archive.createZipEntryMap().toArray()) {
                byte[] content = contents.get(source.getName());
                for (int length : new int[]{1, 8, 700, 2000}) {
                    // What an entry is too short for stays zero
                    Assert.assertArrayEquals(source.getName(), Arrays.copyOf(content, length), source.getBytes(length));
                }
            }
        }
    }

    @Test
    public void readsEntriesOnSeveralThreads() throws IOException {
        try (ArchiveFile archive = new ArchiveFile(file)) {
            InputSource[] sources = archive.createZipEntryMap().toArray();
            Assert.assertEquals(contents.size(), sources.length);
            IntStream.range(0, 2000).parallel().forEach(i -> {
                InputSource source = sources[i % sources.length];
                byte[] content = contents.get(source.getName());
                try (InputStream inputStream = source.openStream()) {
                    byte[] actual = new byte[content.length];
                    int offset = 0;
                    int read;
                    while (offset < actual.length && (read = inputStream.read(actual, offset, actual.length - offset)) > 0) {
                        offset += read;
                    }
                    Assert.assertArrayEquals(source.getName(), content, actual);
                    Assert.assertArrayEquals(source.getName(), Arrays.copyOf(content, 8), source.getBytes(8));
                } catch (IOException exception) {
                    throw new AssertionError(source.getName(), exception);
                }
            });
        }
    }

    @Test(timeout = 10_000)
    public void streamLongerThanItsFileEndsWithTheFile() throws IOException {
        long length = file.length();
        try (FileChannel channel = FileChannel.open(file.toPath())) {
            InputStream inputStream = new FileChannelInputStream(channel, length - 10, 100, 16);
            Assert.assertEquals(10, inputStream.read(new byte[50]));
            Assert.assertEquals(-1, inputStream.read(new byte[50]));
            Assert.assertEquals("The position of the channel does not change", 0, channel.position());
        }
    }

    @Test
    public void streamOfStoredEntryReturnsToMark() throws IOException {
        try (ArchiveFile archive = new ArchiveFile(file)) {
            for (InputSource source : archive.createZipEntryMap().toArray()) {
                byte[] content = contents.get(source.getName());
                if (!source.getName().startsWith("stored") || content.length < 600) {
                    continue;
                }
                InputStream inputStream = source.openStream();
                Assert.assertEquals(100, inputStream.skip(100));
                inputStream.mark(content.length);
                Assert.assertEquals(content[100] & 0xff, inputStream.read());
                Assert.assertEquals(content.length - 200, inputStream.skip(content.length - 200));
                Assert.assertEquals(content[content.length - 99] & 0xff, inputStream.read());
                inputStream.reset();
                Assert.assertEquals(content[100] & 0xff, inputStream.read());
            }
        }
    }
}

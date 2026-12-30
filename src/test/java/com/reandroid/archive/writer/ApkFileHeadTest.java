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
package com.reandroid.archive.writer;

import com.reandroid.archive.Archive;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.archive.io.ArchiveFileEntrySource;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class ApkFileHeadTest {
    private static final String STORED_LIBRARY = "lib/arm64-v8a/libstored.so";
    private static final String DEFLATED_LIBRARY = "lib/arm64-v8a/libdeflated.so";
    private static final String LARGE_LIBRARY = "lib/x86/liblarge.so";
    private static final String[] LIBRARIES = {STORED_LIBRARY, DEFLATED_LIBRARY, LARGE_LIBRARY};

    /** How much two files with the same entries differ in length at most, as they are aligned in another order. */
    private static final int PADDING = 4 * 4096;

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();
    private File input;

    @Before
    public void createInput() throws IOException {
        input = folder.newFile("input.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(input))) {
            addEntry(zip, "assets/first.txt", bytes(1, 500), false);
            addEntry(zip, STORED_LIBRARY, bytes(2, 70_000), true);
            addEntry(zip, DEFLATED_LIBRARY, bytes(3, 90_001), false);
            // Larger than what is copied through the buffer
            addEntry(zip, LARGE_LIBRARY, bytes(4, 3_000_000), true);
            addEntry(zip, "res/last.bin", bytes(5, 333), true);
        }
    }

    @Test
    public void keepsCopiedEntries() throws IOException {
        File expected = write(null, null);
        for (int copied = 0; copied <= LIBRARIES.length; copied++) {
            File actual = write(copied, null);
            assertSameEntries(expected, actual);
            Assert.assertEquals("Entries are in the file twice", expected.length(), actual.length(), PADDING);
        }
    }

    @Test
    public void writesEntriesThatChangedAgain() throws IOException {
        for (String changed : LIBRARIES) {
            Change change = entries -> entries.add(new ByteInputSource(bytes(9, 1234), changed));
            assertSameEntries(write(null, change), write(LIBRARIES.length, change));
        }
    }

    @Test
    public void leavesOutEntriesThatWereRemoved() throws IOException {
        for (String removed : LIBRARIES) {
            Change change = entries -> entries.remove(removed);
            File expected = write(null, change);
            File actual = write(LIBRARIES.length, change);
            assertSameEntries(expected, actual);
            Assert.assertEquals("The removed entry is still in the file", expected.length(), actual.length(), PADDING);
        }
    }

    @Test
    public void writesEntriesCompressedAnotherWayAgain() throws IOException {
        Change change = entries -> {
            entries.getInputSource(STORED_LIBRARY).setMethod(Archive.DEFLATED);
            entries.getInputSource(DEFLATED_LIBRARY).setMethod(Archive.STORED);
        };
        assertSameEntries(write(null, change), write(LIBRARIES.length, change));
    }

    @Test
    public void cutsOffEntriesLongerThanTheArchive() throws IOException {
        Change change = entries -> {
            for (InputSource source : entries.toArray()) {
                if (!source.getAlias().equals("res/last.bin")) {
                    entries.remove(source);
                }
            }
        };
        File actual = write(LIBRARIES.length, change);
        assertSameEntries(write(null, change), actual);
        Assert.assertTrue("The file was not cut off", actual.length() < 1000);
    }

    private interface Change {
        void apply(ZipEntryMap entries);
    }

    /**
     * Writes the entries of the input, changed.
     *
     * @param copied How many of the libraries are copied ahead, or null to write without a head.
     */
    private File write(Integer copied, Change change) throws IOException {
        File output = new File(folder.newFolder(), "output.apk");
        ZipAligner aligner = new ZipAligner();
        aligner.setDefaultAlignment(4);
        aligner.setFileAlignment(name -> name.endsWith(".so"), 4096);

        try (ArchiveFile inputArchive = new ArchiveFile(input); ArchiveFile headArchive = new ArchiveFile(input)) {
            ZipEntryMap entries = inputArchive.createZipEntryMap();
            if (change != null) {
                change.apply(entries);
            }
            ApkFileWriter writer;
            if (copied == null) {
                writer = new ApkFileWriter(output, entries.toArray(true));
            } else {
                ApkFileHead head = new ApkFileHead(output, aligner);
                ZipEntryMap headEntries = headArchive.createZipEntryMap();
                for (int i = 0; i < copied; i++) {
                    head.copy((ArchiveFileEntrySource) headEntries.getInputSource(LIBRARIES[i]));
                }
                writer = new ApkFileWriter(head, entries.toArray(true));
            }
            writer.setZipAligner(aligner);
            writer.write();
        }
        assertAligned(output);
        return output;
    }

    private static void assertAligned(File file) throws IOException {
        try (ArchiveFile archive = new ArchiveFile(file)) {
            for (InputSource source : archive.createZipEntryMap().toArray()) {
                if (source.getMethod() == Archive.STORED && source.getAlias().endsWith(".so")) {
                    long offset = ((ArchiveFileEntrySource) source).getArchiveEntry().getFileOffset();
                    Assert.assertEquals(source.getAlias() + " is not aligned", 0, offset % 4096);
                }
            }
        }
    }

    private static void assertSameEntries(File expected, File actual) throws IOException {
        Map<String, String> expectedEntries = describe(expected);
        Assert.assertFalse(expectedEntries.isEmpty());
        Assert.assertEquals(expectedEntries, describe(actual));
    }

    /** What the file holds by entry name, read by the zip implementation of the platform. */
    private static Map<String, String> describe(File file) throws IOException {
        Map<String, String> entries = new TreeMap<>();
        try (ZipFile zip = new ZipFile(file)) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                CRC32 crc = new CRC32();
                long size = 0;
                byte[] buffer = new byte[8192];
                try (InputStream stream = zip.getInputStream(entry)) {
                    for (int read; (read = stream.read(buffer)) > 0; size += read) {
                        crc.update(buffer, 0, read);
                    }
                }
                Assert.assertEquals("Checksum of " + entry.getName(), entry.getCrc(), crc.getValue());
                Assert.assertEquals("Size of " + entry.getName(), entry.getSize(), size);
                entries.put(entry.getName(), entry.getMethod() + " " + crc.getValue() + " " + size +
                        " " + entry.getCompressedSize() + " " + entry.getTime());
            }
        }
        return entries;
    }

    private static void addEntry(ZipOutputStream zip, String name, byte[] bytes, boolean stored) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(1_600_000_000_000L);
        if (stored) {
            CRC32 crc = new CRC32();
            crc.update(bytes);
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(bytes.length);
            entry.setCrc(crc.getValue());
        }
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }

    /** Bytes that shrink to about half when they are compressed. */
    private static byte[] bytes(int seed, int length) {
        byte[] bytes = new byte[length];
        new Random(seed).nextBytes(bytes);
        for (int i = 0; i < length; i++) {
            bytes[i] &= 0x0f;
        }
        return bytes;
    }
}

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

import com.reandroid.archive.ArchiveEntry;
import com.reandroid.archive.ArchiveInfo;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.io.ArchiveFileEntrySource;
import com.reandroid.archive.io.ZipFileOutput;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The first entries of an archive, copied from another archive before it is known what else the archive
 * holds, for example on another thread while the rest is prepared. {@link ApkFileWriter} then writes the
 * other entries after them.
 * <p>
 * The writer compares the entries with the ones it is told to write. It keeps those up to the first one
 * that is no longer copied as it is, and writes the archive again from there. An entry copied too early
 * only costs the time that took.
 */
public class ApkFileHead implements Closeable {
    private final ZipFileOutput zipOutput;
    private final ZipAligner zipAligner;
    private final HeaderInterceptorChain interceptorChain;
    private final List<ArchiveOutputSource> entries;

    /**
     * @param file The archive to write, replaced if it exists.
     * @param zipAligner Aligns the entries, as the writer of the other entries does.
     */
    public ApkFileHead(File file, ZipAligner zipAligner) throws IOException {
        this.zipOutput = new ZipFileOutput(file);
        this.zipAligner = zipAligner;
        this.interceptorChain = HeaderInterceptorChain.createDefault();
        this.entries = new ArrayList<>();
    }

    /** Sets what the writer of the other entries gets from {@link ApkWriter#setArchiveInfo(ArchiveInfo)}. */
    public void setArchiveInfo(ArchiveInfo archiveInfo) {
        interceptorChain.setArchiveInfo(archiveInfo);
    }

    /** Copies an entry after the ones copied so far, compressed or stored as its archive holds it. */
    public void copy(ArchiveFileEntrySource source) throws IOException {
        ArchiveOutputSource entry = new ArchiveOutputSource(source);
        entry.setHeaderInterceptor(interceptorChain.isDisabled() ? null : interceptorChain);
        if (!entry.copyTo(zipOutput, zipAligner)) {
            throw new IOException("Entry is not compressed as its archive holds it: " + source.getAlias());
        }
        entries.add(entry);
    }

    ZipFileOutput getZipOutput() {
        return zipOutput;
    }

    /**
     * Keeps the entries that are still copied as they are when writing the sources, up to the first one
     * that is not, and cuts off the rest of the file.
     *
     * @return The entries kept, by their name in the archive.
     */
    Map<String, ArchiveOutputSource> keepEntriesOf(InputSource[] sources) throws IOException {
        Map<String, InputSource> sourcesByName = new HashMap<>(sources.length * 2);
        for (InputSource source : sources) {
            sourcesByName.put(source.getAlias(), source);
        }
        Map<String, ArchiveOutputSource> kept = new HashMap<>(entries.size() * 2);
        long end = 0;
        for (ArchiveOutputSource entry : entries) {
            String name = entry.getInputSource().getAlias();
            if (!isSameEntry(entry.getArchiveSource(), sourcesByName.get(name))) {
                break;
            }
            kept.put(name, entry);
            end = entry.getEndOffset();
        }
        zipOutput.truncate(end);
        return kept;
    }

    private static boolean isSameEntry(ArchiveFileEntrySource copied, InputSource source) {
        if (!(source instanceof ArchiveFileEntrySource) || source.getMethod() != copied.getMethod()) {
            return false;
        }
        ArchiveFileEntrySource other = (ArchiveFileEntrySource) source;
        ArchiveEntry copiedEntry = copied.getArchiveEntry();
        ArchiveEntry otherEntry = other.getArchiveEntry();
        return copiedEntry.getFileOffset() == otherEntry.getFileOffset() &&
                copiedEntry.getDataSize() == otherEntry.getDataSize() &&
                copiedEntry.getCrc() == otherEntry.getCrc() &&
                copied.getZipSource().getFile().equals(other.getZipSource().getFile());
    }

    /** Closes the file, which is not an archive unless a writer completed it. */
    @Override
    public void close() throws IOException {
        zipOutput.close();
    }
}

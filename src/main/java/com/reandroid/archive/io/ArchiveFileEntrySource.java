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
package com.reandroid.archive.io;

import com.reandroid.archive.Archive;
import com.reandroid.archive.ArchiveEntry;
import com.reandroid.utils.io.FileUtil;
import com.reandroid.common.FileChannelInputStream;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;

public class ArchiveFileEntrySource extends ArchiveEntrySource<ZipFileInput> {

    public ArchiveFileEntrySource(ZipFileInput zipInput, ArchiveEntry archiveEntry){
        super(zipInput, archiveEntry);
        setSort(archiveEntry.getIndex());
    }

    /**
     * Reads the first bytes of the entry, and little more of the file than they take. Threads can read entries
     * of the same archive with it at the same time.
     */
    @Override
    public byte[] getBytes(int length) throws IOException {
        ArchiveEntry archiveEntry = getArchiveEntry();
        int method = archiveEntry.getMethod();
        if(method != Archive.STORED && method != Archive.DEFLATED){
            return super.getBytes(length);
        }
        InputStream inputStream = new FileChannelInputStream(getZipSource().getFileChannel(),
                archiveEntry.getFileOffset(), archiveEntry.getDataSize(), Math.max(length, HEAD_BUFFER_SIZE));
        if(method == Archive.DEFLATED){
            inputStream = new InflatingInputStream(inputStream, HEAD_BUFFER_SIZE);
        }
        byte[] bytes = new byte[length];
        try{
            int offset = 0;
            int read;
            while(offset < length && (read = inputStream.read(bytes, offset, length - offset)) > 0){
                offset += read;
            }
        }finally{
            inputStream.close();
        }
        return bytes;
    }

    FileChannel getFileChannel() throws IOException {
        ZipFileInput zipInput = getZipSource();
        FileChannel fileChannel = zipInput.getFileChannel();
        fileChannel.position(getArchiveEntry().getFileOffset());
        return fileChannel;
    }

    @Override
    public void write(File file) throws IOException {
        FileChannel fileChannel = getFileChannel();
        if(getMethod() != Archive.STORED || fileChannel == null){
            super.write(file);
            return;
        }
        FileChannel outputChannel = FileUtil.openWriteChannel(file);

        long totalTransferred = 0;
        long remaining = getLength();

        while (remaining > 0) {
            long transferred = outputChannel.transferFrom(fileChannel, totalTransferred, remaining);
            totalTransferred += transferred;
            remaining -= transferred;
        }

        outputChannel.close();
    }

    /** Enough for the tables a deflated entry begins with, so that one read of the file is mostly enough. */
    private static final int HEAD_BUFFER_SIZE = 512;
}

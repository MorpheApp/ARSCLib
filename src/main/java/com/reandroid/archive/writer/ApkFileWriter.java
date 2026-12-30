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

import com.reandroid.archive.InputSource;
import com.reandroid.archive.RenamedInputSource;
import com.reandroid.archive.io.ArchiveFileEntrySource;
import com.reandroid.archive.io.ZipFileOutput;
import com.reandroid.apk.xmlencoder.XMLEncodeSource;
import com.reandroid.arsc.chunk.TableBlock;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ApkFileWriter extends ApkWriter<ZipFileOutput, FileOutputSource> {
    private BufferFileInput buffer;
    private final ApkFileHead head;
    /** The entries of the head that are in the archive already, by name. */
    private Map<String, ArchiveOutputSource> headEntries = Collections.emptyMap();
    public ApkFileWriter(File file, InputSource[] sources) throws IOException {
        super(new ZipFileOutput(file), sources);
        this.head = null;
    }
    /**
     * Writes the archive that begins with the entries of the head, which no other writer can use after this.
     *
     * @param sources All entries of the archive, also the ones the head holds.
     */
    public ApkFileWriter(ApkFileHead head, InputSource[] sources) {
        super(head.getZipOutput(), sources);
        this.head = head;
    }
    @Override
    FileOutputSource[] buildOutputEntries() throws IOException {
        if(head != null){
            headEntries = head.keepEntriesOf(getInputSources());
        }
        return super.buildOutputEntries();
    }
    @Override
    void closeBuffer() throws IOException{
        buffer.close();
    }
    @Override
    void writeApk(FileOutputSource outputSource, ZipAligner zipAligner) throws IOException{
        outputSource.writeApk(getZipOutput(), zipAligner);
    }
    @Override
    void prepareOutputs(FileOutputSource[] outList) throws IOException {
        logMessage("Buffering compress changed files ...");
        BufferFileInput buffer = writeBuffer(outList);
        buffer.unlock();
        this.buffer = buffer;
    }
    @Override
    FileOutputSource[] createOutArray(int length){
        return new FileOutputSource[length];
    }
    @Override
    FileOutputSource toOutputSource(InputSource inputSource){
        FileOutputSource headEntry = headEntries.get(inputSource.getAlias());
        if(headEntry != null){
            return headEntry;
        }
        if(inputSource instanceof ArchiveFileEntrySource){
            return new ArchiveOutputSource(inputSource);
        }
        if(inputSource instanceof RenamedInputSource){
            RenamedInputSource<?> renamedInputSource = ((RenamedInputSource<?>) inputSource);
            if(renamedInputSource.getParentInputSource(ArchiveFileEntrySource.class) != null){
                return new RenamedArchiveSource(renamedInputSource);
            }
        }
        return new FileOutputSource(inputSource);
    }

    private BufferFileInput writeBuffer(FileOutputSource[] outputList) throws IOException {
        File bufferFile = getBufferFile();
        BufferFileOutput output = new BufferFileOutput(bufferFile);
        BufferFileInput input = new BufferFileInput(bufferFile);
        compressEncodedFiles(outputList);
        FileOutputSource tableSource = null;
        int length = outputList.length;
        for(int i = 0; i < length; i++){
            FileOutputSource fileOutputSource = outputList[i];
            InputSource inputSource = fileOutputSource.getInputSource();
            if(tableSource == null && TableBlock.FILE_NAME.equals(inputSource.getAlias())){
                tableSource = fileOutputSource;
                continue;
            }
            onCompressFileProgress(inputSource.getAlias(),
                    inputSource.getMethod(),
                    output.position());
            fileOutputSource.makeBuffer(input, output);
        }
        // The table is the largest entry by far, and it is written into the archive as it is encoded rather
        // than to the buffer first. It is encoded after every other entry, which can add to it, as the
        // entries are all in the buffer before the archive is written.
        if(tableSource != null){
            tableSource.prepareDirectWrite();
        }
        output.close();
        return input;
    }
    /**
     * Compresses the XML files that are encoded already on all cores. Other sources are left to be read one
     * after another, as reading them can change what they share, such as the table XML files are encoded with.
     */
    private static void compressEncodedFiles(FileOutputSource[] outputList) throws IOException {
        List<FileOutputSource> encodedFiles = new ArrayList<>();
        for (FileOutputSource outputSource : outputList) {
            InputSource inputSource = outputSource.getInputSource();
            if (inputSource instanceof XMLEncodeSource && ((XMLEncodeSource) inputSource).isEncoded()) {
                encodedFiles.add(outputSource);
            }
        }
        try {
            encodedFiles.parallelStream().forEach(outputSource -> {
                try {
                    outputSource.compressAhead();
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
    }
    private File getBufferFile(){
        File file = getZipOutput().getFile();
        File dir = file.getParentFile();
        String name = file.getAbsolutePath();
        name = "tmp" + name.hashCode();
        File bufFile;
        if(dir != null){
            bufFile = new File(dir, name);
        }else {
            bufFile = new File(name);
        }
        bufFile.deleteOnExit();
        return bufFile;
    }
}

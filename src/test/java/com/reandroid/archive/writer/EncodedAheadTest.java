package com.reandroid.archive.writer;

import com.reandroid.apk.ApkModule;
import com.reandroid.apk.ApkModuleTest;
import com.reandroid.apk.xmlencoder.XMLEncodeSource;
import com.reandroid.archive.Archive;
import com.reandroid.archive.BlockInputSource;
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.xml.source.XMLStringParserSource;
import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class EncodedAheadTest {

    private static byte[] write(boolean ahead) throws IOException {
        ApkModule module = new ApkModuleTest().createApkModule();
        TableBlock table = module.getTableBlock();
        for (int i = 0; i < 50; i++) {
            StringBuilder xml = new StringBuilder("<root>");
            for (int j = 0; j < i; j++) {
                xml.append("<item name=\"").append(i * j).append("\"/>");
            }
            String path = "res/xml/file_" + i + ".xml";
            XMLEncodeSource source = new XMLEncodeSource(table.pickOne(),
                    new XMLStringParserSource(path, xml.append("</root>").toString()));
            source.setMethod(i % 5 == 0 ? Archive.STORED : Archive.DEFLATED);
            module.add(source);
        }
        InputSource tableSource = module.getZipEntryMap().getInputSource(TableBlock.FILE_NAME);
        Assert.assertTrue(tableSource instanceof BlockInputSource);
        if (ahead) {
            ((BlockInputSource<?>) tableSource).encodeAhead();
            for (InputSource source : module.getZipEntryMap().listInputSources()) {
                // Not every one, so that some are still encoded as they are written
                if (source instanceof XMLEncodeSource && !source.getAlias().contains("7")) {
                    source.getLength();
                    Assert.assertTrue(((XMLEncodeSource) source).isEncoded());
                }
            }
        }
        File file = File.createTempFile("ahead", ".apk");
        try {
            module.writeApk(file);
            return Files.readAllBytes(file.toPath());
        } finally {
            Files.delete(file.toPath());
        }
    }

    @Test
    public void archiveIsTheSameWhenEncodedAhead() throws IOException {
        Assert.assertArrayEquals(write(false), write(true));
    }

    @Test
    public void bytesAreHeldUntilDisposed() throws IOException {
        TableBlock table = new ApkModuleTest().createApkModule().getTableBlock();
        BlockInputSource<TableBlock> source = new BlockInputSource<>(TableBlock.FILE_NAME, table);
        byte[] expected = source.getBytes();
        source.encodeAhead();
        byte[] encoded = source.getBytes();
        Assert.assertArrayEquals(expected, encoded);
        Assert.assertSame(encoded, source.getBytes());
        Assert.assertEquals(expected.length, source.getLength());
        source.disposeInputSource();
        Assert.assertNotSame(encoded, source.getBytes());
        Assert.assertArrayEquals(expected, source.getBytes());
    }
}

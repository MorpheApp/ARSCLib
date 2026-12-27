package com.reandroid.arsc.header;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.arsc.chunk.ChunkType;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class InfoHeaderTest {

    // Type, header size and chunk size of a compiled xml file, and the first byte of its string pool
    private static final byte[] XML_HEADER = {3, 0, 8, 0, 36, 1, 0, 0, 1};

    @Test
    public void readsHeaderFromStream() throws IOException {
        InfoHeader header = InfoHeader.readHeaderBlock(new ByteArrayInputStream(XML_HEADER));

        Assert.assertEquals(ChunkType.XML, header.getChunkType());
        Assert.assertEquals(8, header.getHeaderSize());
        Assert.assertEquals(292, header.getChunkSize());
    }

    @Test
    public void tellsCompiledXmlFromText() {
        Assert.assertTrue(isCompiled(XML_HEADER));
        Assert.assertFalse(isCompiled("<?xml version=\"1.0\"?>".getBytes(StandardCharsets.UTF_8)));
        Assert.assertFalse(isCompiled(new byte[0]));
    }

    private static boolean isCompiled(byte[] bytes) {
        return ResXmlDocument.isResXmlBlock(new ByteInputSource(bytes, "res/raw/a.xml"));
    }
}

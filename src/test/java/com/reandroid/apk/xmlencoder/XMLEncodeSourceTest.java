package com.reandroid.apk.xmlencoder;

import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.chunk.xml.ResXmlNode;
import com.reandroid.arsc.chunk.xml.ResXmlTextNode;
import com.reandroid.utils.collection.CollectionUtil;
import com.reandroid.xml.XMLFactory;
import com.reandroid.xml.source.XMLParserSource;
import org.junit.Assert;
import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

public class XMLEncodeSourceTest {

    @Test
    public void testComments() throws IOException {
        ResXmlDocument document = encode("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<!-- secret 1 -->\n"
                + "<config>\n"
                + "    <!-- secret 2 -->\n"
                + "    <!---->\n"
                + "    <domain><!-- secret 3 -->example.com</domain>\n"
                + "    <empty><!-- secret 4 --></empty>\n"
                + "    <!-- secret 5 -->\n"
                + "</config>\n"
                + "<!-- secret 6 -->\n");

        List<ResXmlNode> nodes = CollectionUtil.toList(document.recursive());
        Assert.assertEquals(4, nodes.size());
        Assert.assertEquals("config", ((ResXmlElement) nodes.get(0)).getName());
        Assert.assertEquals("domain", ((ResXmlElement) nodes.get(1)).getName());
        Assert.assertEquals("example.com", ((ResXmlTextNode) nodes.get(2)).getText());
        Assert.assertEquals("empty", ((ResXmlElement) nodes.get(3)).getName());
        document.getStringPool().iterator().forEachRemaining(string ->
                Assert.assertFalse(string.get(), string.get().contains("secret")));
    }

    private static ResXmlDocument encode(String xml) throws IOException {
        XMLEncodeSource source = new XMLEncodeSource(
                new TableBlock().getOrCreatePackage(0x7f, "com.example"),
                new XMLParserSource() {
                    @Override
                    public XmlPullParser getParser() throws XmlPullParserException {
                        return XMLFactory.newPullParser(xml);
                    }
                    @Override
                    public String getPath() {
                        return "res/xml/config.xml";
                    }
                });
        ResXmlDocument document = new ResXmlDocument();
        document.readBytes(new ByteArrayInputStream(source.getBytes()));
        return document;
    }
}

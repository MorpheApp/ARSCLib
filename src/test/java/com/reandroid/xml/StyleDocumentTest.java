package com.reandroid.xml;

import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.item.StyleItem;
import com.reandroid.arsc.item.StyleSpan;
import com.reandroid.arsc.item.TableString;
import com.reandroid.arsc.pool.TableStringPool;
import org.junit.Assert;
import org.junit.Test;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.Iterator;

public class StyleDocumentTest {

    @Test
    public void testStyledString() throws IOException, XmlPullParserException {
        StyleDocument styleDocument = StyleDocument.parseStyledString("<u>복사하기</u>");
        TableBlock tableBlock = new TableBlock();
        TableString tableString = tableBlock.getTableStringPool().getOrCreate(styleDocument);
        Assert.assertNotNull(tableString);
        styleDocument = StyleDocument.parseStyledString(STYLED_XML_STRING_1);
        String xml = styleDocument.getXml(true);
        Assert.assertEquals(STYLED_XML_STRING_1, xml);
        String styled = styleDocument.getRawText();
        Assert.assertEquals(STYLED_STRING_1, styled);
        String html = styleDocument.getHtml();
        Assert.assertEquals(STYLED_HTML_STRING_1, html);
    }


    @Test
    public void testStyledAndPlainString() throws IOException, XmlPullParserException {
        String str = "This is <b>bold</b> text.";
        String strAttr = "This is <b color=\"#ff0000\">bold</b> text.";
        TableBlock tableBlock = new TableBlock();
        TableStringPool stringPool = tableBlock.getTableStringPool();

        TableString styledString = stringPool.getOrCreate(StyleDocument.parseStyledString(str));
        Assert.assertNotNull(styledString);
        Assert.assertTrue("styled-hasStyle=false", styledString.hasStyle());
        Assert.assertEquals(str, styledString.getXml());
        Assert.assertNotEquals(str, styledString.get());

        TableString styledStringAttribute = stringPool.getOrCreate(StyleDocument.parseStyledString(strAttr));
        Assert.assertNotNull(styledStringAttribute);
        Assert.assertTrue("styled-attr-hasStyle=false", styledStringAttribute.hasStyle());
        Assert.assertEquals(strAttr, styledStringAttribute.getXml());
        Assert.assertNotEquals(strAttr, styledStringAttribute.get());

        TableString plainString = stringPool.getOrCreate(str);
        Assert.assertNotNull(plainString);
        Assert.assertFalse("plain-hasStyle=true", plainString.hasStyle());
        Assert.assertEquals(str, plainString.getXml());
        Assert.assertEquals(str, plainString.get());
        Assert.assertFalse(styledString.equalsValue(plainString.get()));

        TableString plainStringAttribute = stringPool.getOrCreate(strAttr);
        Assert.assertNotNull(plainStringAttribute);
        Assert.assertFalse("plain-attr-hasStyle=true", plainStringAttribute.hasStyle());

        Assert.assertEquals(str, plainString.getXml());
        Assert.assertEquals(str, plainString.get());
        Assert.assertEquals(styledString.get(), styledStringAttribute.get());
        Assert.assertNotEquals(styledString.getXml(), styledStringAttribute.getXml());
    }

    @Test
    public void testSpansOfDecodedString() throws IOException, XmlPullParserException {
        for (String xml : new String[]{
                "a <b>b</b> c", "<b>b</b>", "<b>b</b>c", "a<b>b</b>", "a<b>bc</b>d", "<b><i>a</i></b>",
                "<b><i><u>ab</u></i></b>", "<b>a<i>b</i></b>", "<b><i>a</i>b</b>", "<b>a</b><i>b</i>",
                "<b>ab<i>cd</i>ef</b>", "<b><i>a</i><i>b</i></b>", "a<br />b", "<br />ab", "ab<br />",
                "<br /><b>a</b>", "<b>a<br />b</b>", "<a href=\"x\">1</a><a href=\"y\">2</a>"}) {
            TableString decoded = encode(xml);
            Assert.assertEquals(xml, decoded.getXml());
            Assert.assertEquals(StyleDocument.parseStyledString(xml).getRawText(), decoded.get());
            Assert.assertEquals(xml, describeSpans(decoded), describeSpans(encode(decoded.getXml())));
        }
        Assert.assertEquals("b:2,2", describeSpans(encode("a <b>b</b> c")));
        Assert.assertEquals("br:1,0", describeSpans(encode("a<br />b")));
    }

    @Test
    public void testSpansOutOfOrder() {
        // The inner tag first, which is the order of the tool that aapt2 replaced
        TableString string = newStyledString("abcd", "i", 0, 1, "b", 0, 3);
        Assert.assertEquals("<b><i>ab</i>cd</b>", string.getXml());
        // Tags that overlap are cut, as xml has no such tags
        string = newStyledString("abcd", "b", 0, 2, "i", 1, 3);
        Assert.assertEquals("<b>a<i>bc</i></b>d", string.getXml());
        // Positions after the end of the text are ignored
        string = newStyledString("abcd", "b", 1, 9, "i", 7, 8, "u", 1, 2);
        Assert.assertEquals("a<u>bc</u>d", string.getXml());
    }

    private static TableString encode(String xml) throws IOException, XmlPullParserException {
        return new TableBlock().getTableStringPool().getOrCreate(StyleDocument.parseStyledString(xml));
    }

    private static TableString newStyledString(String text, Object... spans) {
        TableString string = new TableBlock().getTableStringPool().getOrCreate(text);
        StyleItem style = string.getOrCreateStyle();
        for (int i = 0; i < spans.length; i += 3) {
            style.add((String) spans[i], (int) spans[i + 1], (int) spans[i + 2]);
        }
        return string;
    }

    private static String describeSpans(TableString string) {
        StringBuilder builder = new StringBuilder();
        Iterator<StyleSpan> iterator = string.getStyle().getSpans();
        while (iterator.hasNext()) {
            StyleSpan span = iterator.next();
            if (builder.length() != 0) {
                builder.append(' ');
            }
            builder.append(span.getTagWithAttributes()).append(':')
                    .append(span.getFirstChar()).append(',').append(span.getLastChar());
        }
        return builder.toString();
    }

    private static final String STYLED_XML_STRING_1 = "<br>\n   </br><font color=\"#E7E7E7\" size=\"bold\">%1dThe quick </font>brown<font color=\"#FF0000\"> fox &lt;jumps </font>over<a /> the lazy dog<b />";
    private static final String STYLED_STRING_1 = "\n" +
            "   %1dThe quick brown fox <jumps over the lazy dog";
    private static final String STYLED_HTML_STRING_1 = "<br>\n" +
            "   </br><font;color=#E7E7E7;size=bold>%1dThe quick </font>brown<font;color=#FF0000> fox <jumps </font>over<a /> the lazy dog<b />";
}

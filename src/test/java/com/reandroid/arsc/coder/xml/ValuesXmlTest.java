package com.reandroid.arsc.coder.xml;

import com.reandroid.TestUtils;
import com.reandroid.apk.framework.InternalFrameworks;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.coder.EncodeResult;
import com.reandroid.arsc.coder.ReferenceString;
import com.reandroid.arsc.coder.ValueCoder;
import com.reandroid.arsc.model.FrameworkTable;
import com.reandroid.arsc.item.StringItem;
import com.reandroid.arsc.value.AttributeDataFormat;
import com.reandroid.arsc.value.AttributeType;
import com.reandroid.arsc.value.DataType;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ResValueMap;
import com.reandroid.xml.XMLFactory;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;

public class ValuesXmlTest {

    private static final String STYLE_ITEM = "<item name=\"android:textSize\">1sp</item>";

    private FrameworkTable framework;
    private PackageBlock packageBlock;

    @Before
    public void createPackage() {
        framework = InternalFrameworks.INSTANCE.getLatest().getTableBlock();
        TableBlock tableBlock = new TableBlock();
        packageBlock = tableBlock.newPackage(TestUtils.MAIN_PACKAGE_ID, TestUtils.MAIN_PACKAGE_NAME);
        tableBlock.addFramework(framework);
    }

    @Test
    public void testThemeAttributeWithoutType() throws Exception {
        int own = define("attr", "ownAttr").getResourceId();
        int accent = framework("attr", "colorAccent");

        Assert.assertEquals(own, encode("color", "<color name=\"a\">?ownAttr</color>").getData());
        ResValue value = encode("color", "<color name=\"b\">?android:colorAccent</color>");
        Assert.assertEquals(DataType.ATTRIBUTE, value.getDataType());
        Assert.assertEquals(accent, value.getData());
        Assert.assertEquals(accent, encode("color", "<color name=\"c\">?android:attr/colorAccent</color>").getData());

        ResValueMap item = item(encodeEntry("style",
                "<style name=\"d\"><item name=\"android:textColor\">?android:colorAccent</item></style>"), 0);
        Assert.assertEquals(DataType.ATTRIBUTE, item.getDataType());
        Assert.assertEquals(accent, item.getData());

        EncodeResult unknown = ValueCoder.encodeReference(packageBlock, "?missingAttr");
        Assert.assertTrue("An attribute that does not exist is an error", unknown.isError());
    }

    @Test
    public void testTextThatStartsWithQuestionMark() throws Exception {
        for (String text : new String[]{"?", "??", "?!", "???", "?a b", "?-", "?1"}) {
            Assert.assertNull(text, ValueCoder.encodeReference(packageBlock, text));
        }
        // A string never leaves out the type, so that a translation such as this one stays text
        Assert.assertEquals("?word", encode("string", "<string name=\"a\">?word</string>").getDataAsString());
        Assert.assertEquals("?word", item(encodeEntry("array",
                "<string-array name=\"b\"><item>?word</item></string-array>"), 0).getDataAsString());
        Assert.assertEquals("?word", item(encodeEntry("plurals",
                "<plurals name=\"c\"><item quantity=\"other\">?word</item></plurals>"), 0).getDataAsString());
        Assert.assertEquals(framework("attr", "colorAccent"),
                encode("string", "<string name=\"d\">?android:attr/colorAccent</string>").getData());
    }

    @Test
    public void testPrivateResource() throws Exception {
        int height = framework("dimen", "status_bar_height");
        Assert.assertEquals(height,
                encode("dimen", "<dimen name=\"a\">@*android:dimen/status_bar_height</dimen>").getData());
        Assert.assertEquals(framework("string", "ok"),
                encode("string", "<string name=\"b\">@*android:string/ok</string>").getData());
        Assert.assertEquals(height, item(encodeEntry("style",
                "<style name=\"c\"><item name=\"android:layout_height\">@*android:dimen/status_bar_height</item></style>"),
                0).getData());

        ReferenceString reference = ReferenceString.parseReference("@*android:dimen/status_bar_height");
        Assert.assertEquals("android", reference.packageName);
        Assert.assertEquals("@android:dimen/status_bar_height", reference.toString());
    }

    @Test
    public void testStyleParent() throws Exception {
        int base = define("style", "Base").getResourceId();
        int theme = framework("style", "Theme");

        Assert.assertEquals(base, parentOf("parent=\"@style/Base\""));
        Assert.assertEquals(base, parentOf("parent=\"style/Base\""));
        Assert.assertEquals(base, parentOf("parent=\"Base\""));
        Assert.assertEquals(base, parentOf("parent=\"@Base\""));
        Assert.assertEquals(theme, parentOf("parent=\"@android:style/Theme\""));
        Assert.assertEquals(theme, parentOf("parent=\"@*android:style/Theme\""));
        Assert.assertEquals(theme, parentOf("parent=\"android:style/Theme\""));
        Assert.assertEquals(theme, parentOf("parent=\"android:Theme\""));
        Assert.assertEquals(theme, parentOf("parent=\"@android:Theme\""));
        Assert.assertEquals(0x7f0a0001, parentOf("parent=\"@0x7f0a0001\""));
        Assert.assertEquals(0, parentOf("parent=\"@null\""));
        Assert.assertEquals(0, parentOf("parent=\"\""));
        Assert.assertEquals(0, parentOf(""));
        for (String parent : new String[]{"Missing", "@style/Missing", "android:Missing", "Missing style"}) {
            String error = null;
            try {
                parentOf("parent=\"" + parent + "\"");
            } catch (XmlEncodeException exception) {
                error = exception.getMessage();
            }
            Assert.assertNotNull(parent, error);
            Assert.assertTrue(error, error.contains("Missing"));
        }
    }

    @Test
    public void testStyleParentOfDottedName() throws Exception {
        int base = define("style", "Base").getResourceId();
        int child = encodeEntry("style", "<style name=\"Base.Child\">" + STYLE_ITEM + "</style>").getResourceId();

        Assert.assertEquals(base, parentOf(packageBlock.getEntry("", "style", "Base.Child")));
        Assert.assertEquals(child, parentOf(encodeEntry("style",
                "<style name=\"Base.Child.Last\">" + STYLE_ITEM + "</style>")));
        Assert.assertEquals(0, parentOf(encodeEntry("style",
                "<style name=\"Base.None\" parent=\"\">" + STYLE_ITEM + "</style>")));
        Assert.assertEquals("Only an existing style is a parent", 0, parentOf(encodeEntry("style",
                "<style name=\"Missing.Child\">" + STYLE_ITEM + "</style>")));
    }

    @Test
    public void testCDataAndComments() throws Exception {
        Assert.assertEquals("<b>a</b> & b",
                encode("string", "<string name=\"a\"><![CDATA[<b>a</b> & b]]></string>").getDataAsString());
        Assert.assertEquals("a <b> c",
                encode("string", "<string name=\"b\">a <!-- Not text --><![CDATA[<b>]]> c</string>").getDataAsString());
        Assert.assertEquals("a <x> b", item(encodeEntry("array",
                "<string-array name=\"c\"><item>a <![CDATA[<x>]]><!-- Not text --> b</item></string-array>"),
                0).getDataAsString());
        Assert.assertEquals("<x>", item(encodeEntry("plurals",
                "<plurals name=\"d\"><item quantity=\"other\"><!-- Not text --><![CDATA[<x>]]></item></plurals>"),
                0).getDataAsString());
        Assert.assertEquals(DataType.DIMENSION, encode("dimen",
                "<dimen name=\"e\"><!-- Not text -->1dp</dimen>").getDataType());
        Assert.assertEquals(DataType.DIMENSION, item(encodeEntry("style",
                "<style name=\"f\"><item name=\"android:textSize\"><!-- Not text -->1sp</item></style>"),
                0).getDataType());

        ResValue styled = encode("string",
                "<string name=\"g\">a <![CDATA[<x> & ]]><b>b<![CDATA[>]]></b><!-- Not text --> c</string>");
        Assert.assertEquals("a <x> & b> c", styled.getDataAsPoolString().getStyleDocument().getRawText());
        Assert.assertEquals("a &lt;x&gt; &amp; <b>b&gt;</b> c",
                styled.getDataAsPoolString().getStyleDocument().getXml(true));
    }

    @Test
    public void testEmptyBags() throws Exception {
        for (String content : new String[]{"/>", "></TAG>", ">\n    </TAG>", "><!-- Nothing --></TAG>"}) {
            assertEmptyBag("style", "style", content);
            assertEmptyBag("plurals", "plurals", content);
            assertEmptyBag("array", "array", content);
            assertEmptyBag("array", "string-array", content);
            assertEmptyBag("array", "integer-array", content);
        }
        Entry attr = encodeEntry("attr", "<attr name=\"a\"/>");
        Assert.assertEquals("Without a format any value is accepted",
                AttributeDataFormat.ANY.getMask(), formatsOf(attr));
        Assert.assertEquals(0, formatsOf(encodeEntry("attr", "<attr name=\"b\" formats=\"\"/>")));
        // An entry of another type is a value
        Assert.assertEquals(framework("attr", "colorAccent"),
                encode("attr", "<attr name=\"c\">?android:attr/colorAccent</attr>").getData());
        Assert.assertEquals("", encode("string", "<string name=\"d\"/>").getDataAsString());
    }

    @Test
    public void testAttributeFormat() throws Exception {
        define("id", "one");
        define("id", "two");
        int color = AttributeDataFormat.COLOR.getMask();
        int bool = AttributeDataFormat.BOOL.getMask();

        Assert.assertEquals(color, formatsOf(encodeEntry("attr", "<attr name=\"a\" format=\"color\"/>")));
        Assert.assertEquals(color, formatsOf(encodeEntry("attr", "<attr name=\"a\" formats=\"color\"/>")));
        Assert.assertEquals(color | bool,
                formatsOf(encodeEntry("attr", "<attr name=\"b\" format=\"color|boolean\"></attr>")));
        Assert.assertEquals(bool, formatsOf(encodeEntry("attr", "<attr name=\"c\" format=\"bool\"/>")));

        Entry flags = encodeEntry("attr", "<attr name=\"d\" format=\"color|flags\">"
                + "<flag name=\"one\" value=\"0x1\"/><flag name=\"two\" value=\"0x2\"/></attr>");
        Assert.assertEquals(color | AttributeDataFormat.FLAG.getMask(), formatsOf(flags));
        Assert.assertEquals(3, flags.getResValueMapArray().size());
        Assert.assertEquals(AttributeDataFormat.ENUM.getMask(), formatsOf(encodeEntry("attr",
                "<attr name=\"e\" format=\"enum\"><enum name=\"one\" value=\"1\"/></attr>")));

        Entry range = encodeEntry("attr", "<attr name=\"f\" format=\"integer\" min=\"1\" max=\"5\"/>");
        Assert.assertEquals(AttributeDataFormat.INTEGER.getMask(), formatsOf(range));
        Assert.assertEquals(1, range.getResTableMapEntry().getByType(AttributeType.MIN).getData());
        Assert.assertEquals(5, range.getResTableMapEntry().getByType(AttributeType.MAX).getData());
    }

    @Test
    public void testPluralItemsAreStrings() throws Exception {
        String[] texts = new String[]{"100%", "1.50", "10dp", "007", "true", "#fff"};
        for (int i = 0; i < texts.length; i++) {
            Assert.assertEquals(texts[i], item(encodeEntry("plurals",
                    "<plurals name=\"a" + i + "\"><item quantity=\"other\">" + texts[i] + "</item></plurals>"),
                    0).getDataAsString());
        }
        int ok = framework("string", "ok");
        Assert.assertEquals(ok, item(encodeEntry("plurals",
                "<plurals name=\"b\"><item quantity=\"other\">@android:string/ok</item></plurals>"),
                0).getData());
    }

    @Test
    public void testLastDefinitionReplacesBag() throws Exception {
        int base = define("style", "Base").getResourceId();
        encodeEntry("style", "<style name=\"a\" parent=\"@style/Base\">" + STYLE_ITEM + "</style>");
        Entry style = packageBlock.getEntry("", "style", "a");
        Assert.assertEquals(base, parentOf(style));

        encodeEntry("style", "<style name=\"a\"><item name=\"android:textSize\">2sp</item></style>");
        Assert.assertEquals(1, style.getResValueMapArray().size());
        Assert.assertEquals("2.0sp", item(style, 0).decodeValue());
        Assert.assertEquals(0, parentOf(style));

        encodeEntry("array", "<string-array name=\"b\"><item>1</item><item>2</item></string-array>");
        Entry array = encodeEntry("array", "<string-array name=\"b\"><item>3</item></string-array>");
        Assert.assertEquals(1, array.getResValueMapArray().size());
        Assert.assertEquals("3", item(array, 0).getDataAsString());

        encodeEntry("string", "<string name=\"c\">1</string>");
        Assert.assertEquals("2", encode("string", "<string name=\"c\">2</string>").getDataAsString());
    }

    @Test
    public void testWhiteSpaceAroundValues() throws Exception {
        int accent = framework("color", "white");
        Assert.assertEquals(accent, encode("color",
                "<color name=\"a\">\n        @android:color/white\n    </color>").getData());
        Assert.assertEquals(DataType.COLOR_RGB8, encode("color", "<color name=\"b\"> #ff0000 </color>").getDataType());
        Assert.assertEquals("10.0dp", encode("dimen", "<dimen name=\"c\">\n 10dp\n</dimen>").decodeValue());
        Assert.assertEquals(DataType.BOOLEAN, encode("bool", "<bool name=\"d\"> true </bool>").getDataType());
        Assert.assertEquals(5, encode("integer", "<integer name=\"e\"> 5 </integer>").getData());

        Entry style = encodeEntry("style", "<style name=\"f\">\n"
                + "<item name=\"android:textSize\"> 1sp </item>\n"
                + "<item name=\"android:background\">\n  @null\n </item>\n"
                + "<item name=\"android:text\"> 1 </item>\n"
                + "</style>");
        Assert.assertEquals("1.0sp", item(style, 0).decodeValue());
        Assert.assertEquals(DataType.REFERENCE, item(style, 1).getDataType());
        Assert.assertEquals(0, item(style, 1).getData());
        Assert.assertEquals("Text keeps its white space", " 1 ", item(style, 2).getDataAsString());

        Entry array = encodeEntry("array", "<array name=\"g\"><item>\n @android:color/white\n </item>"
                + "<item> 1 </item><item> @user/name </item></array>");
        Assert.assertEquals(accent, item(array, 0).getData());
        Assert.assertEquals(" 1 ", item(array, 1).getDataAsString());
        Assert.assertEquals(" @user/name ", item(array, 2).getDataAsString());
        Assert.assertEquals(1, item(encodeEntry("array",
                "<integer-array name=\"h\"><item> 1 </item></integer-array>"), 0).getData());

        Assert.assertEquals(" 1 ", encode("string", "<string name=\"i\"> 1 </string>").getDataAsString());
        Assert.assertEquals(framework("string", "ok"),
                encode("string", "<string name=\"j\"> @android:string/ok </string>").getData());
    }

    @Test
    public void testStyledTextOfStyle() throws Exception {
        ResValueMap item = item(encodeEntry("style",
                "<style name=\"a\"><item name=\"android:text\">a <b>b</b> &amp; c</item></style>"), 0);
        Assert.assertEquals(framework("attr", "text"), item.getNameId());
        Assert.assertEquals(DataType.STRING, item.getDataType());
        Assert.assertEquals("a b & c", item.getDataAsPoolString().getStyleDocument().getRawText());
        Assert.assertEquals("a <b>b</b> &amp; c", item.getDataAsPoolString().getStyleDocument().getXml(true));
    }

    @Test
    public void testTagsForComments() throws Exception {
        Entry last = define("string", "b");
        Entry first = encodeEntry("string",
                "<string name=\"a\">1</string>\n<!-- c -->\n<skip/>\n<eat-comment/><string name=\"b\">2</string>");
        Assert.assertEquals("1", first.getResValue().getDataAsString());
        Assert.assertEquals("2", last.getResValue().getDataAsString());
    }

    @Test
    public void testAttributesForTools() throws Exception {
        String tools = " xmlns:tools=\"http://schemas.android.com/tools\" tools:ignore=\"x\"";
        Assert.assertEquals("b", encode("string", "<string name=\"a\"" + tools + ">b</string>").getDataAsString());

        Entry style = encodeEntry("style", "<style name=\"a\"" + tools + ">"
                + "<item name=\"android:textSize\" tools:targetApi=\"30\">1sp</item></style>");
        Assert.assertEquals(1, style.getResValueMapArray().size());
        Assert.assertEquals("1.0sp", item(style, 0).decodeValue());

        Entry array = encodeEntry("array", "<string-array name=\"a\"" + tools + ">"
                + "<item tools:ignore=\"x\">b</item></string-array>");
        Assert.assertTrue(array.getResTableMapEntry().isArray());
        Assert.assertEquals("b", item(array, 0).getDataAsString());

        Entry plurals = encodeEntry("plurals", "<plurals name=\"a\"" + tools + ">"
                + "<item quantity=\"other\" tools:ignore=\"x\">b</item></plurals>");
        Assert.assertTrue(plurals.getResTableMapEntry().isPlural());
        Assert.assertEquals("b", item(plurals, 0).getDataAsString());
    }

    @Test
    public void testUnknownAttributes() {
        for (String xml : new String[]{
                "<style name=\"a\" xmlns:app=\"http://schemas.android.com/apk/res-auto\" app:parent=\"b\"/>",
                "<style name=\"a\"><item nme=\"android:textSize\">1sp</item></style>"}) {
            try {
                encodeEntry("style", xml);
            } catch (IOException | XmlPullParserException expected) {
                continue;
            }
            Assert.fail("Mistakes are not ignored: " + xml);
        }
    }

    @Test
    public void testStyledStringReplacedByTextWithTags() throws Exception {
        Assert.assertTrue(encode("string", "<string name=\"a\">A <b>bold</b> word</string>")
                .getDataAsPoolString().hasStyle());

        StringItem text = encode("string", "<string name=\"a\">A &lt;b>bold&lt;/b> word</string>")
                .getDataAsPoolString();
        Assert.assertFalse(text.hasStyle());
        Assert.assertEquals("A <b>bold</b> word", text.get());
    }

    private void assertEmptyBag(String type, String tag, String content) throws IOException, XmlPullParserException {
        String xml = "<" + tag + " name=\"empty\"" + content.replace("TAG", tag);
        Entry entry = encodeEntry(type, xml);
        Assert.assertTrue(xml, entry.isComplex());
        Assert.assertEquals(xml, 0, entry.getResValueMapArray().size());
        entry.setNull(true);
    }

    private static int formatsOf(Entry attr) {
        return attr.getResTableMapEntry().getByType(AttributeType.FORMATS).getData();
    }

    private int parentOf(String attribute) throws IOException, XmlPullParserException {
        return parentOf(encodeEntry("style", "<style name=\"Test\" " + attribute + ">" + STYLE_ITEM + "</style>"));
    }

    private static int parentOf(Entry style) {
        return style.getResTableMapEntry().getParentId();
    }

    private int framework(String type, String name) {
        return framework.getResource("android", type, name).getResourceId();
    }

    private Entry define(String type, String name) {
        return packageBlock.getOrCreate("", type, name);
    }

    private ResValue encode(String type, String xml) throws IOException, XmlPullParserException {
        return encodeEntry(type, xml).getResValue();
    }

    private Entry encodeEntry(String type, String xml) throws IOException, XmlPullParserException {
        String name = xml.substring(xml.indexOf("name=\"") + 6);
        Entry entry = define(type, name.substring(0, name.indexOf('"')));
        XmlCoder.getInstance().VALUES_XML.encode(
                XMLFactory.newPullParser("<resources>" + xml + "</resources>"), entry.getTypeBlock());
        return entry;
    }

    private static ResValueMap item(Entry entry, int index) {
        return entry.getResValueMapArray().get(index);
    }
}

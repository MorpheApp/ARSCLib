package com.reandroid.arsc.chunk.xml;

import com.reandroid.apk.AndroidFrameworks;
import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.model.ResourceLibrary;
import com.reandroid.arsc.value.DataType;
import com.reandroid.common.Namespace;
import com.reandroid.xml.XMLFactory;
import org.junit.Assert;
import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlSerializer;

import java.io.IOException;
import java.io.StringWriter;

public class ResXmlDocumentTest {
    @Test
    public void testXmlNodes(){
        ResXmlDocument document = new ResXmlDocument();
        ResXmlElement root = document.getOrCreateElement("manifest");
        ResXmlElement child = root.newElement("child");
        child.setNamespace(Namespace.Util.URI_RES_AUTO, "prefix");

        Assert.assertEquals("prefix:child", child.getName(true));

        child.setNamespace(null, null);

        Assert.assertEquals("child", child.getName(true));

        String text = "Xml text node";
        child.newText().setText(text);

        Assert.assertEquals(1, child.getTextsCount());
        Assert.assertEquals(text, child.getTexts().next().getText());

        child.remove(child.iterator().next());

        Assert.assertEquals(0, child.getTextsCount());
        Assert.assertEquals(0, child.size());

        root.newElement("child");
        root.newElement("child-2");

        Assert.assertEquals(3, root.getElementsCount());
        Assert.assertEquals(2, root.getElementsCount("child"));
        Assert.assertEquals(1, root.getElementsCount("child-2"));
        Assert.assertEquals(0, root.getElementsCount("child-3"));
        Assert.assertEquals(3, root.size());

        Assert.assertNotNull("Element not found <child>", root.getElement("child"));
        root.remove(root.getElement("child"));
        Assert.assertEquals(1, root.getElementsCount("child"));
        root.clear();
        Assert.assertEquals("Child nodes cleared", 0, root.size());
    }
    @Test
    public void testAddAttribute(){
        ResXmlDocument document = new ResXmlDocument();
        ResXmlElement root = document.getOrCreateElement("manifest");
        ResXmlAttribute attribute = root.getOrCreateAttribute(
                        null,
                        null,
                        "package", 0);
        attribute.setDataAsString("com.example.package");
        Assert.assertNotNull(root.searchAttributeByName("package"));

        attribute = root.getOrCreateAttribute(
                Namespace.Util.URI_RES_AUTO,
                Namespace.Util.PREFIX_APP,
                "attr_1", 0x7f010000);
        attribute.setValueAsBoolean(true);

        Assert.assertNotNull(root.searchAttributeByResourceId(0x7f010000));
    }
    @Test
    public void testRemoveAttribute(){
        ResXmlDocument document = new ResXmlDocument();
        ResXmlElement root = document.getOrCreateElement("manifest");
        ResXmlAttribute attribute = root.getOrCreateAttribute(
                null,
                null,
                "package", 0);
        attribute.setDataAsString("com.example.package");
        root.removeAttribute(attribute);

        Assert.assertNull(root.searchAttributeByName("package"));

        attribute = root.getOrCreateAttribute(
                Namespace.Util.URI_RES_AUTO,
                Namespace.Util.PREFIX_APP,
                "attr_1", 0x7f010000);
        attribute.setValueAsBoolean(true);

        root.removeAttribute(attribute);

        Assert.assertNull(root.searchAttributeByResourceId(0x7f010000));

        attribute = root.getOrCreateAttribute(
                Namespace.Util.URI_ANDROID,
                Namespace.Util.PREFIX_ANDROID,
                "attr_1", 0x7f010000);
        attribute.setValueAsBoolean(true);

        attribute = root.getOrCreateAttribute(
                Namespace.Util.URI_RES_AUTO,
                Namespace.Util.PREFIX_APP,
                "attr_2", 0x7f010000);
        attribute.setValueAsBoolean(true);

        attribute = root.searchAttributeByResourceId(0x7f010000);

        root.removeAttribute(attribute);
        Assert.assertEquals("Attribute count", 0, root.getAttributeCount());
    }
    @Test
    public void testEncodeDecodeXml() throws XmlPullParserException, IOException {
        ResXmlDocument document = new ResXmlDocument();
        document.setApkFile(createEmptyApkModule());

        XmlPullParser parser = XMLFactory.newPullParser(XML_STRING);
        document.parse(parser);

        ResXmlElement root = document.getDocumentElement();
        Assert.assertNotNull(root);
        Assert.assertEquals(4, root.size());
        Assert.assertEquals(2, root.getNamespaceCount());
        Assert.assertEquals(12, root.getAttributeCount());

        ResXmlAttribute attribute = root.searchAttributeByName("style");
        Assert.assertNotNull(attribute);

        StringWriter writer = new StringWriter();
        XmlSerializer serializer = XMLFactory.newSerializer(writer);
        document.serialize(serializer);
        writer.close();
        document.refreshFull();

        String org = XML_STRING;
        String decoded = writer.toString();
        org = org.replaceAll("\\s+", "");
        decoded = decoded.replaceAll("\\s+", "");
        Assert.assertEquals(org, decoded);
    }
    @Test
    public void testThemeAttributeWithoutType() throws IOException, XmlPullParserException {
        TableBlock tableBlock = createEmptyTable();
        int accent = tableBlock.getResource("android", "attr", "colorAccent").getResourceId();

        ResXmlAttribute attribute = parseAttribute(tableBlock, "android:background=\"?android:colorAccent\"");
        Assert.assertEquals(DataType.ATTRIBUTE, attribute.getDataType());
        Assert.assertEquals(accent, attribute.getData());

        attribute = parseAttribute(tableBlock, "android:text=\"?\"");
        Assert.assertEquals("?", attribute.getDataAsString());
    }
    @Test
    public void testStringOfAttributeWithoutId() throws IOException, XmlPullParserException {
        for (String value : new String[]{"?word", "?android:attr/colorAccent", "@handle", "@android:string/ok",
                "@null", "#fff", "#tag", "\\?word", "\\\\", "\\1", "1", "1.5", "true", "0x10", "10dp", "?"}) {
            assertStaysString("text", value);
        }
    }
    @Test
    public void testStringThatLooksLikeAnotherValue() throws IOException, XmlPullParserException {
        for (String name : new String[]{"android:value", "android:background", "android:text"}) {
            for (String value : new String[]{"1234567890", "-1", "1.5", "true", "0x10", "10dp", "50%", "@null"}) {
                assertStaysString(name, value);
            }
        }
        ResXmlAttribute attribute = parseAttribute(createEmptyTable(), "android:text=\"10\"");
        Assert.assertTrue("Only escaped if needed", attribute.getParentChunk().toXmlString().contains("text=\"10\""));
    }
    @Test
    public void testAttributesForTools() throws IOException, XmlPullParserException {
        ResXmlDocument document = new ResXmlDocument();
        document.setPackageBlock(createEmptyTable().getOrCreatePackage(0x7f, "com.example"));
        document.parse(XMLFactory.newPullParser("<View xmlns:android=\"" + Namespace.Util.URI_ANDROID + "\""
                + " xmlns:tools=\"http://schemas.android.com/tools\""
                + " tools:ignore=\"x\" android:text=\"a\" tools:text=\"b\"/>"));
        ResXmlElement element = document.getDocumentElement();
        Assert.assertEquals(1, element.getAttributeCount());
        Assert.assertEquals("a", element.getAttributes().next().getDataAsString());
        Assert.assertFalse("Namespace is unused", document.toXmlString().contains("tools"));
    }
    private static void assertStaysString(String name, String value) throws IOException, XmlPullParserException {
        ResXmlAttribute attribute = parseAttribute(createEmptyTable(), name + "=\"text\"");
        attribute.setDataAsString(value);
        ResXmlDocument document = attribute.getParentChunk();

        ResXmlDocument encoded = new ResXmlDocument();
        encoded.setPackageBlock(document.getPackageBlock());
        encoded.parse(XMLFactory.newPullParser(document.toXmlString()));
        ResXmlAttribute result = encoded.getDocumentElement().getAttributes().next();
        Assert.assertEquals(name + "=" + value, DataType.STRING, result.getDataType());
        Assert.assertEquals(name, value, result.getDataAsString());
    }
    private static ResXmlAttribute parseAttribute(TableBlock tableBlock, String attribute)
            throws IOException, XmlPullParserException {
        ResXmlDocument document = new ResXmlDocument();
        document.setPackageBlock(tableBlock.getOrCreatePackage(0x7f, "com.example"));
        document.parse(XMLFactory.newPullParser("<View xmlns:android=\"" + Namespace.Util.URI_ANDROID + "\" "
                + attribute + "/>"));
        return document.getDocumentElement().getAttributes().next();
    }
    private static ApkModule createEmptyApkModule() throws IOException {
        ApkModule apkModule = new ApkModule();
        apkModule.setTableBlock(createEmptyTable());
        return apkModule;
    }
    private static TableBlock createEmptyTable() throws IOException {
        TableBlock tableBlock = new TableBlock();
        tableBlock.addFramework(AndroidFrameworks.getLatest().getTableBlock());
        tableBlock.refresh();
        return tableBlock;
    }
    private static final String XML_STRING = "<?xml version='1.0' encoding='utf-8' ?>\n" +
            "<manifest android:configChanges=\"keyboardHidden|orientation|screenSize\"\n" +
            "          android:title=\"60%\"\n" +
            "          android:versionCode=\"1\"\n"+
            "          android:versionName=\"1.0\"\n" +
            "          android:compileSdkVersion=\"32\"\n" +
            "          android:compileSdkVersionCodename=\"12\"\n" +
            "          app:r0x7f0501ab=\"0x00000005\"\n" +
            "          package=\"com.example.package\"\n" +
            "          platformBuildVersionCode=\"32\"\n" +
            "          platformBuildVersionName=\"12\"\n" +
            "          platformBuildVersionName=\"duplicate\"\n" +
            "          style=\"@android:style/Widget\"" +
            "          xmlns:app=\"http://schemas.android.com/apk/res-auto\""+
            "          xmlns:android=\"http://schemas.android.com/apk/res/android\">\n" +
            "  <!--Comment Text1-->\n" +
            "  <uses-sdk android:minSdkVersion=\"21\"\n" +
            "            android:targetSdkVersion=\"32\" />\n" +
            "  <uses-permission android:name=\"android.permission.WRITE_EXTERNAL_STORAGE\"\n" +
            "                   android:maxSdkVersion=\"28\" />\n" +
            "  <uses-permission android:name=\"android.permission.READ_EXTERNAL_STORAGE\" />\n" +
            "</manifest>";
}

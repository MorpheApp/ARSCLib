package com.reandroid.xml;

import org.junit.Assert;
import org.junit.Test;

public class SpanAttributesDecoderTest {
    @Test
    public void testDecoding() {
        StyleElement element = new StyleElement();
        element.setName("tag");
        testDecoding(element, "name1=;name2=value2");
        testDecoding(element, "=name1=;name2=value2");
        testDecoding(element, "name1");
        testDecoding(element, "href=https://example.com/?bb=cc;qq=4;id=xyz;style=color:black; width:100%; nowrap;");
    }
    public void testDecoding(StyleElement element, String attrs) {
        new SpanAttributesDecoder(element, attrs).decode();
        Assert.assertEquals(";" + attrs, element.getSpanAttributes());
    }

    @Test
    public void testEmptyAttribute() {
        StyleElement element = new Span.Builder("annotation;paragraph=", 0, 1).toElement();
        Assert.assertEquals("", element.getAttribute("paragraph").getDataAsString());
        Assert.assertEquals("annotation;paragraph=", element.getTagWithAttributes());

        element = new Span.Builder("a;href=x;title=", 0, 1).toElement();
        Assert.assertEquals("x", element.getAttribute("href").getDataAsString());
        Assert.assertEquals("", element.getAttribute("title").getDataAsString());
        Assert.assertEquals("a;href=x;title=", element.getTagWithAttributes());
    }

    @Test
    public void testUnknownAttributes() {
        for (String tag : new String[]{"a;data-id=5", "a;1=x", "a;text", "a;=", "a;=x;b=c"}) {
            Assert.assertEquals(tag, new Span.Builder(tag, 0, 1).toElement().getTagWithAttributes());
        }
    }
}

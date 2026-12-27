package com.reandroid.arsc.coder;

import org.junit.Assert;
import org.junit.Test;

public class CoderTest {
    @Test
    public void testCoder(){
        for(String decoded : DECODED_VALUES){
            EncodeResult encodeResult = ValueCoder.encode(decoded);
            Assert.assertNotNull("Fail to encode: " + decoded, encodeResult);
            String decoded2 = ValueCoder.decode(encodeResult.dataType, encodeResult.value);
            Assert.assertEquals(decoded, decoded2);
        }
    }
    @Test
    public void testLeadingDecimalPoint() {
        assertEncodes(".5", "0.5");
        assertEncodes("-.5", "-0.5");
        assertEncodes(".5dp", "0.5dp");
        assertEncodes("-.25sp", "-0.25sp");
        assertEncodes(".5%", "0.5%");
        for (String text : new String[]{".", "-", "-.", "..", ".a", ".MainActivity", ".dp", ".5.5"}) {
            Assert.assertNull(text, ValueCoder.encode(text));
        }
    }
    @Test
    public void testLargeDimension() {
        assertEncodes("65535.5px", "65535.5px");
        // There are no bits left for the fraction
        assertEncodes("100000.5px", "100000.0px");
        assertEncodes("-100000.5px", "-100000.0px");
        assertEncodes("7000000.5%", "7000000.0%");
    }
    @Test
    public void testDecodedTextStaysText() {
        for (String text : new String[]{"1", "-1", ".5", "-.5", ".5dp", "true", "10 dp", "#fff", "@a", "\\1"}) {
            String escaped = XmlSanitizer.escapeDecodedValue(text);
            Assert.assertNull(escaped, ValueCoder.encode(escaped));
            Assert.assertEquals(text, XmlSanitizer.unEscapeSpecialCharacter(escaped));
        }
    }
    private static void assertEncodes(String text, String decoded) {
        EncodeResult encodeResult = ValueCoder.encode(text);
        Assert.assertNotNull("Fail to encode: " + text, encodeResult);
        Assert.assertEquals(decoded, ValueCoder.decode(encodeResult.dataType, encodeResult.value));
    }
    private static final String[] DECODED_VALUES = new String[]{
            "10.1dp",
            "-10.1dp",
            "100.0sp",
            "200.0pt",
            "-100.0mm",
            "400.0in",
            "100.0%p",
            "50.0%",
            "-50.0%",
            "#ffaa",
            "#ffaabb",
            "#ffaabbcc",
            "123456",
            "-123456",
            "123.45",
            "-123.45",
            "1.45E19",
            "1.45E-19",
            "0xdef01234",
            "true",
            "false",
            "@null",
            "@empty"
    };
}

package com.reandroid.identifiers;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.value.Entry;
import org.junit.Assert;
import org.junit.Test;

public class TableIdentifierTest {

    @Test
    public void testNamesThatDifferByCase() {
        PackageBlock packageBlock = new TableBlock().getOrCreatePackage(0x7f, "com.example");
        for (String type : new String[]{"id", "string", "style", "dimen", "drawable", "layout"}) {
            packageBlock.getOrCreate("", type, "seekBar").setDataAsBoolean(true);
            packageBlock.getOrCreate("", type, "seekbar").setDataAsBoolean(true);
        }

        validateNames(packageBlock, false);
        Assert.assertNotNull(packageBlock.getEntry("", "drawable", "seekBar"));

        validateNames(packageBlock, true);
        for (String type : new String[]{"id", "string", "style", "dimen"}) {
            Assert.assertNotNull(type, packageBlock.getEntry("", type, "seekBar"));
            Assert.assertNotNull(type, packageBlock.getEntry("", type, "seekbar"));
        }
        for (String type : new String[]{"drawable", "layout"}) {
            Assert.assertNull("The files overwrite each other", packageBlock.getEntry("", type, "seekBar"));
            Assert.assertNull(packageBlock.getEntry("", type, "seekbar"));
            Entry entry = packageBlock.getEntry("", type, type + "_0x7f0"
                    + (type.equals("drawable") ? 5 : 6) + "0000");
            Assert.assertNotNull(entry);
        }
    }

    private static void validateNames(PackageBlock packageBlock, boolean caseInsensitive) {
        TableIdentifier identifier = new TableIdentifier();
        identifier.setCaseInsensitive(caseInsensitive);
        identifier.load(packageBlock.getTableBlock());
        identifier.validateSpecNames();
    }
}

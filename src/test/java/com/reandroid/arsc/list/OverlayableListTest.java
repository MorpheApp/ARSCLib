package com.reandroid.arsc.list;

import com.reandroid.arsc.chunk.Overlayable;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import org.junit.Assert;
import org.junit.Test;

public class OverlayableListTest {

    private static final int PUBLIC = 0x1;
    private static final int SYSTEM = 0x2;

    private static OverlayableList newList() {
        PackageBlock packageBlock = new TableBlock().newPackage(0x7f, "com.test.app");
        return packageBlock.getOverlayableList();
    }

    private static void add(OverlayableList list, String name, String actor, int flags) {
        Overlayable overlayable = list.createNext();
        overlayable.setName(name);
        overlayable.setActor(actor);
        overlayable.createOverlayablePolicy().setFlags(flags);
    }

    @Test
    public void testMergeKeepsDifferentNamesApart() {
        for (String actor : new String[]{null, "overlay://theme"}) {
            OverlayableList list = newList();
            add(list, "First", actor, PUBLIC);
            OverlayableList other = newList();
            add(other, "Second", actor, SYSTEM);

            list.merge(other);

            Assert.assertEquals(2, list.size());
            Assert.assertNotNull(list.get("First").getByFlag(PUBLIC));
            Assert.assertNull(list.get("First").getByFlag(SYSTEM));
            Assert.assertNotNull(list.get("Second").getByFlag(SYSTEM));
        }
    }

    @Test
    public void testMergeOfTheSameName() {
        OverlayableList list = newList();
        add(list, "First", null, PUBLIC);
        add(list, "Second", null, PUBLIC);
        OverlayableList other = newList();
        add(other, "Second", null, SYSTEM);

        list.merge(other);

        Assert.assertEquals(2, list.size());
        Assert.assertEquals(1, list.get("First").getPolicyList().size());
        Assert.assertEquals(2, list.get("Second").getPolicyList().size());
    }

    @Test
    public void testMergeKeepsTheActorIfTheOtherHasNone() {
        OverlayableList list = newList();
        add(list, "First", "overlay://theme", PUBLIC);
        OverlayableList other = newList();
        add(other, "First", null, SYSTEM);

        list.merge(other);

        Assert.assertEquals(1, list.size());
        Assert.assertEquals("overlay://theme", list.get("First").getActor());
        Assert.assertEquals(2, list.get("First").getPolicyList().size());

        add(other, "Second", "overlay://other", PUBLIC);
        list.merge(other);

        Assert.assertEquals("overlay://other", list.get("Second").getActor());
    }
}

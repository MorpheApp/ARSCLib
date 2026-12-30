package com.reandroid.arsc.array;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.value.ResConfig;
import org.junit.Assert;
import org.junit.Test;

public class TypeBlockArrayTest {

    private static SpecTypePair newPair() {
        PackageBlock packageBlock = new TableBlock().newPackage(0x7f, "com.example");
        return packageBlock.getOrCreateSpecTypePair("string");
    }

    @Test
    public void blocksAreFoundWhileOthersAreAdded() {
        SpecTypePair pair = newPair();
        TypeBlock[] blocks = new TypeBlock[300];
        for (int i = 0; i < blocks.length; i++) {
            String qualifiers = "-sw" + (i + 100) + "dp";
            blocks[i] = (i & 1) == 0
                    ? pair.getOrCreateTypeBlock(qualifiers)
                    : pair.getOrCreateTypeBlock(ResConfig.parse(qualifiers));
            Assert.assertSame(blocks[i], pair.getTypeBlock(qualifiers));
            Assert.assertSame(blocks[i / 2], pair.getOrCreateTypeBlock("-sw" + (i / 2 + 100) + "dp"));
        }
        for (int i = 0; i < blocks.length; i++) {
            Assert.assertSame(blocks[i], pair.getTypeBlock(ResConfig.parse("-sw" + (i + 100) + "dp")));
        }
        Assert.assertNull(pair.getTypeBlock("-sw99dp"));
    }

    @Test
    public void removedAndChangedBlocksAreNotFound() {
        SpecTypePair pair = newPair();
        TypeBlock german = pair.getOrCreateTypeBlock("-de");
        TypeBlock french = pair.getOrCreateTypeBlock("-fr");
        pair.getTypeBlockArray().remove(german);
        Assert.assertNull(pair.getTypeBlock("-de"));
        Assert.assertSame(french, pair.getTypeBlock("-fr"));

        french.setQualifiers("-it");
        TypeBlock spanish = pair.getOrCreateTypeBlock("-es");
        Assert.assertNull(pair.getTypeBlock("-fr"));
        Assert.assertSame(french, pair.getTypeBlock("-it"));
        Assert.assertSame(spanish, pair.getTypeBlock(ResConfig.parse("-es")));
    }
}

package com.reandroid.arsc.chunk.xml;

import com.reandroid.app.AndroidManifest;
import com.reandroid.arsc.value.DataType;
import org.junit.Assert;
import org.junit.Test;

public class AndroidManifestBlockTest {
    @Test
    public void testHexadecimalVersions() {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        Assert.assertNull(manifest.getVersionCode());
        Assert.assertNull(manifest.getMinSdkVersion());

        manifest.setVersionCode(1);
        manifest.setMinSdkVersion(2);
        manifest.setTargetSdkVersion(3);
        Assert.assertEquals(Integer.valueOf(1), manifest.getVersionCode());
        Assert.assertEquals(Integer.valueOf(2), manifest.getMinSdkVersion());
        Assert.assertEquals(Integer.valueOf(3), manifest.getTargetSdkVersion());

        ResXmlElement manifestElement = manifest.getManifestElement();
        ResXmlElement usesSdk = manifestElement.getElement(AndroidManifest.TAG_uses_sdk);
        manifestElement.searchAttributeByResourceId(AndroidManifest.ID_versionCode).setTypeAndData(DataType.HEX, 0x10);
        usesSdk.searchAttributeByResourceId(AndroidManifest.ID_minSdkVersion).setTypeAndData(DataType.HEX, 0x1a);
        usesSdk.searchAttributeByResourceId(AndroidManifest.ID_targetSdkVersion).setTypeAndData(DataType.HEX, 0x24);
        Assert.assertEquals(Integer.valueOf(16), manifest.getVersionCode());
        Assert.assertEquals(Integer.valueOf(26), manifest.getMinSdkVersion());
        Assert.assertEquals(Integer.valueOf(36), manifest.getTargetSdkVersion());

        // The codename of a preview release is not a version.
        usesSdk.searchAttributeByResourceId(AndroidManifest.ID_minSdkVersion).setDataAsString("Baklava");
        Assert.assertNull(manifest.getMinSdkVersion());
    }
}

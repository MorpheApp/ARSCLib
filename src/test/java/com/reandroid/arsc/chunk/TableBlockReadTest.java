/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reandroid.arsc.chunk;

import com.reandroid.arsc.value.Entry;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class TableBlockReadTest {

    @Test
    public void readsStringsBesidePackages() throws IOException {
        // The strings of the larger table are read on another thread
        for (int count : new int[]{10, 20_000}) {
            byte[] bytes = createTable(count);
            Assert.assertEquals(count > 1000, bytes.length > 1024 * 1024);

            List<Integer> positions = new ArrayList<>();
            TableBlock tableBlock = new TableBlock();
            tableBlock.readBytes(new ByteArrayInputStream(bytes), (position, length) -> positions.add(position));

            PackageBlock packageBlock = tableBlock.pickOne();
            for (int i = 0; i < count; i++) {
                Entry entry = packageBlock.getEntry("", "string", "name_" + i);
                Assert.assertNotNull("Missing entry " + i, entry);
                Assert.assertEquals(text(i), entry.getResValue().getDataAsString());
            }
            Assert.assertEquals("Strings are linked to the entries", packageBlock.getEntry("", "string", "name_3"),
                    tableBlock.getStringPool().getString(text(3)).getUsers(Entry.class).next());

            for (int i = 1; i < positions.size(); i++) {
                Assert.assertTrue("Progress goes back", positions.get(i - 1) <= positions.get(i));
            }

            tableBlock.refresh();
            Assert.assertArrayEquals(bytes, tableBlock.getBytes());
        }
    }

    private static byte[] createTable(int count) {
        TableBlock tableBlock = new TableBlock();
        PackageBlock packageBlock = tableBlock.newPackage(0x7f, "com.example");
        for (int i = 0; i < count; i++) {
            packageBlock.getOrCreate("", "string", "name_" + i).setDataAsString(text(i));
        }
        tableBlock.refresh();
        return tableBlock.getBytes();
    }

    private static String text(int i) {
        return "The text of the string number " + i;
    }
}

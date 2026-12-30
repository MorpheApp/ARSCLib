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
package com.reandroid.arsc.io;

import com.reandroid.arsc.base.Block;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;

/**
 * Reads blocks on other threads, each from its own part of a reader. A block read this way may change
 * nothing but itself, and nothing may use it before {@link #await()} returns.
 */
public class ParallelReader {
    private final int minSize;
    private final List<ReadTask> tasks = new ArrayList<>();

    /**
     * @param minSize The size in bytes from which a block is read on another thread. Reading a smaller one
     * takes less time than handing it over.
     */
    public ParallelReader(int minSize) {
        this.minSize = minSize;
    }

    /**
     * Reads a block that is the next bytes of the reader, and moves the reader past them.
     *
     * @param size The size of the block in bytes.
     */
    public void read(Block block, BlockReader reader, int size) throws IOException {
        if (size < minSize || size > reader.available()) {
            block.readBytes(reader);
            return;
        }
        BlockReader blockReader = reader.create(size);
        // Only the thread that hands the blocks over reports its progress
        blockReader.setReadProgress(null);
        reader.offset(size);
        ReadTask task = new ReadTask(block, blockReader);
        tasks.add(task);
        ForkJoinPool.commonPool().execute(task);
    }

    /**
     * Waits until every block is read. This thread reads the blocks no other thread began with, from the last
     * one on, as other threads begin with the first one.
     *
     * @throws IOException What reading the first of the blocks that could not be read failed with.
     */
    public void await() throws IOException {
        for (int i = tasks.size() - 1; i >= 0; i--) {
            tasks.get(i).quietlyJoin();
        }
        for (ReadTask task : tasks) {
            if (task.failure != null) {
                throw task.failure;
            }
            // Throws what else reading the block failed with
            task.join();
        }
        tasks.clear();
    }

    private static class ReadTask extends RecursiveAction {
        private final transient Block block;
        private final transient BlockReader reader;
        private transient IOException failure;

        ReadTask(Block block, BlockReader reader) {
            this.block = block;
            this.reader = reader;
        }
        @Override
        protected void compute() {
            try {
                block.readBytes(reader);
            } catch (IOException exception) {
                failure = exception;
            }
        }
    }
}

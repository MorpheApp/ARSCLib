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
package com.reandroid.xml;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Builds the document of a text and its spans, with the tag of a span around its characters.
 * */
public class StyleSpanEventSet {

    private final String text;
    private final List<Span> spanList;
    private int spanIndex;

    private StyleSpanEventSet(String text, List<Span> spanList) {
        this.text = text;
        this.spanList = spanList;
    }

    /**
     * Appends the text from start to end, and the tags of the spans that start in it.
     * */
    private void build(XMLNodeTree parent, int start, int end) {
        while (spanIndex < spanList.size()) {
            Span span = spanList.get(spanIndex);
            int first = span.getFirstChar();
            if (first >= end) {
                break;
            }
            spanIndex ++;
            appendText(parent, start, first);
            // An empty tag has its last character before the first one
            int last = isEmpty(span) ? first : Math.min(span.getLastChar() + 1, end);
            StyleElement element = span.toElement();
            parent.add(element);
            build(element, first, last);
            start = last;
        }
        appendText(parent, start, end);
    }
    private void appendText(XMLNodeTree parent, int start, int end) {
        end = Math.min(end, text.length());
        if (start < end) {
            parent.newText(text.substring(start, end));
        }
    }

    public static StyleDocument serialize(String text, SpanSet<?> spanSet) {
        StyleDocument document = new StyleDocument();
        // The extra position is for empty tags at the end of the text
        new StyleSpanEventSet(text, listSpans(text.length(), spanSet))
                .build(document, 0, text.length() + 1);
        return document;
    }
    private static List<Span> listSpans(int textLength, SpanSet<?> spanSet) {
        List<Span> results = new ArrayList<>(spanSet.getSpansCount());
        Iterator<? extends Span> iterator = spanSet.getSpans();
        while (iterator.hasNext()) {
            Span span = iterator.next();
            int first = span.getFirstChar();
            if (first >= 0 && first <= textLength && span.getLastChar() <= textLength) {
                results.add(span);
            }
        }
        // Outer tags come before the ones inside them, and the sort keeps the order of equal spans
        results.sort(Comparator.comparingInt(Span::getFirstChar)
                .thenComparing(span -> !isEmpty(span))
                .thenComparing(Span::getLastChar, Comparator.reverseOrder()));
        return results;
    }
    private static boolean isEmpty(Span span) {
        return span.getLastChar() < span.getFirstChar();
    }
}

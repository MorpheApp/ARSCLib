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
package com.reandroid.arsc.coder.xml;

import com.reandroid.arsc.array.ResValueMapArray;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.coder.CoderSetting;
import com.reandroid.arsc.coder.EncodeResult;
import com.reandroid.arsc.coder.ValueCoder;
import com.reandroid.arsc.coder.XmlSanitizer;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.item.TypeString;
import com.reandroid.arsc.list.ExtraChunkList;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.AttributeDataFormat;
import com.reandroid.arsc.value.AttributeType;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResConfig;
import com.reandroid.arsc.value.ResTableMapEntry;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ResValueMap;
import com.reandroid.arsc.value.ValueHeader;
import com.reandroid.arsc.value.DataType;
import com.reandroid.common.Namespace;
import com.reandroid.utils.StringsUtil;
import com.reandroid.utils.io.IOUtil;
import com.reandroid.xml.StyleDocument;
import com.reandroid.xml.XMLAttribute;
import com.reandroid.xml.XMLElement;
import com.reandroid.xml.XMLFactory;
import com.reandroid.xml.XMLUtil;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlSerializer;

import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.function.Predicate;

public class XmlCoder {

    private static XmlCoder sInstance;

    public final ValuesXml VALUES_XML;

    private CoderSetting setting;

    public XmlCoder() {
        VALUES_XML = new ValuesXml(this);
    }

    public CoderSetting getSetting() {
        CoderSetting setting = this.setting;
        if (setting == null) {
            setting = new CoderSetting();
            this.setting = setting;
        }
        return setting;
    }
    public void setSetting(CoderSetting setting) {
        this.setting = setting;
    }

    public XmlStringDecoder getStringDecoder() {
        return getSetting().getStringDecoder();
    }

    /**
     * Use getSetting().setLogger(logger);
     * */
    @Deprecated
    public void setLogger(XmlCoderLogger logger) {
        getSetting().setLogger(logger);
    }
    /**
     * Use getSetting().getLogger();
     * */
    @Deprecated
    public XmlCoderLogger getLogger() {
        return getSetting().getLogger();
    }

    public static class ValuesXml {

        private final BagRootAttribute BAG_ROOT_ATTRIBUTE = new BagRootAttribute();
        private final BagChild BAG_CHILD;
        private final XmlCoder xmlCoder;

        public ValuesXml(XmlCoder xmlCoder) {
            this.xmlCoder = xmlCoder;
            this.BAG_CHILD = new BagChild(this);
        }

        public XmlStringDecoder getStringDecoder() {
            return xmlCoder.getStringDecoder();
        }
        public boolean isAapt() {
            return xmlCoder.getSetting().isAapt();
        }

        public void decodeTable(File resourcesDir,
                                TableBlock tableBlock,
                                Predicate<Entry> decodedEntries) throws IOException {
            logMessage("Resource table ...");
            ValuesDirectorySerializer directorySerializer =
                    new ValuesDirectorySerializer(resourcesDir);
            decodeTable(directorySerializer, tableBlock, decodedEntries);
            logMessage("Finished resource table");
        }
        public void decodeTable(ValuesSerializerFactory serializerFactory,
                                  TableBlock tableBlock,
                                  Predicate<Entry> decodedEntries) throws IOException {
            int size = tableBlock.size();
            for (int i = 0; i < size; i++) {
                decodePackage(serializerFactory, tableBlock.get(i), decodedEntries);
            }
        }
        public void decodePackage(ValuesSerializerFactory serializerFactory,
                           PackageBlock packageBlock,
                           Predicate<Entry> decodedEntries) throws IOException {

            packageBlock.sortTypes();

            Iterator<SpecTypePair> specs = packageBlock.getSpecTypePairs();

            while (specs.hasNext()) {
                SpecTypePair specTypePair = specs.next();
                Iterator<ResConfig> configs = specTypePair.uniqueConfigs();
                int size = specTypePair.countTypeBlocks();
                int i = 0;
                while (configs.hasNext()) {
                    ResConfig resConfig = configs.next();
                    i ++;
                    TypeBlock typeBlock = specTypePair.getTypeBlock(resConfig);
                    logVerbose(i + "/" + size + " " + packageBlock.getName()
                            + ":" + typeBlock.getTypeName() + resConfig.getQualifiers());
                    XmlSerializer serializer = serializerFactory.createSerializer(typeBlock);
                    int entriesCount = decode(serializer, specTypePair, resConfig, decodedEntries);
                    serializerFactory.onFinish(serializer, entriesCount);
                }
            }
        }
        public int decode(XmlSerializer serializer,
                           SpecTypePair specTypePair,
                           ResConfig resConfig,
                           Predicate<Entry> decodedEntries) throws IOException {
            Iterator<ResourceEntry> resources = specTypePair.getResources();
            return decode(serializer, resources, resConfig, decodedEntries);
        }
        public int decode(XmlSerializer serializer,
                           Iterator<ResourceEntry> resources,
                           ResConfig resConfig,
                           Predicate<Entry> decodedEntries) throws IOException {
            int entriesCount = 0;
            while (resources.hasNext()) {
                ResourceEntry resourceEntry = resources.next();
                boolean decoded = decode(serializer,
                        resourceEntry,
                        resConfig,
                        decodedEntries);
                if (decoded) {
                    entriesCount++;
                }
            }
            return entriesCount;
        }
        public boolean decode(XmlSerializer serializer,
                           ResourceEntry resourceEntry,
                           ResConfig resConfig,
                           Predicate<Entry> decodedEntries) throws IOException {
            Entry entry = resourceEntry.get(resConfig);
            if (entry == null || decodedEntries.test(entry)) {
                return false;
            }
            if (entry.isComplex()) {
                decodeBag(serializer, entry);
            } else if (!entry.isNull()) {
                decodeScalar(serializer, entry);
            } else {
                return false;
            }
            return true;
        }
        private void decodeBag(XmlSerializer serializer, Entry entry) throws IOException {
            String tag = startEntry(serializer, entry);
            BAG_ROOT_ATTRIBUTE.decode(serializer, entry);
            int childCount = BAG_CHILD.decode(serializer, entry);
            endEntry(serializer, tag, childCount != 0);
        }
        private void decodeScalar(XmlSerializer serializer, Entry entry) throws IOException {
            String tag = startEntry(serializer, entry);
            if (ignoreIdValue(entry)) {
                endEntry(serializer, tag);
                return;
            }
            ResValue resValue = entry.getResValue();
            if (resValue.getDataType() == DataType.STRING) {
                getStringDecoder().serializeText(resValue.getDataAsPoolString(), serializer);
            } else {
                resValue.serializeText(serializer, false);
            }
            endEntry(serializer, tag);
        }
        private String startEntry(XmlSerializer serializer, Entry entry) throws IOException {
            String tag = entry.getXmlTag();
            XmlDecodeUtil.entryIndent(serializer);
            serializer.startTag(null, tag);
            serializer.attribute(null, ATTR_name, entry.getName());
            return tag;
        }
        private void endEntry(XmlSerializer serializer, String tag) throws IOException {
            endEntry(serializer, tag, false);
        }
        private void endEntry(XmlSerializer serializer, String tag, boolean indent) throws IOException {
            if (indent) {
                XmlDecodeUtil.entryIndent(serializer);
            }
            serializer.endTag(null, tag);
        }
        private boolean ignoreIdValue(Entry entry) {
            if (!TypeString.isTypeId(entry.getTypeName())) {
                return false;
            }
            if (isAapt()) {
                return true;
            }
            ResValue resValue = entry.getResValue();
            DataType dataType = resValue.getDataType();
            if (dataType == DataType.BOOLEAN) {
                return true;
            }
            if (dataType == DataType.STRING) {
                String value = resValue.getDataAsString();
                return value == null || value.length() == 0;
            }
            return false;
        }
        public void encode(File valuesXmlFile, PackageBlock packageBlock) throws IOException, XmlPullParserException {
            XmlPullParser parser = XMLFactory.newPullParser(valuesXmlFile);
            File parent = valuesXmlFile.getParentFile();
            if (parent == null || PackageBlock.DIRECTORY_NAME_VALUES.equalsIgnoreCase(parent.getName())) {
                ExtraChunkList<?> chunkList = packageBlock.extraChunkListForFile(valuesXmlFile.getName());
                if (chunkList != null) {
                    chunkList.parse(parser);
                    return;
                }
            }
            TypeBlock typeBlock = packageBlock.getOrCreateTypeBlock(
                    XmlEncodeUtil.getQualifiersFromValuesXml(valuesXmlFile),
                    XmlEncodeUtil.getTypeFromValuesXml(valuesXmlFile));

            encode(parser, typeBlock);
        }
        public void encode(XmlPullParser parser, TypeBlock typeBlock) throws IOException, XmlPullParserException {
            int event = parser.getEventType();
            boolean documentStarted = false;
            if (event == XmlPullParser.START_DOCUMENT) {
                documentStarted = true;
                parser.next();
            }
            event = XMLUtil.ensureStartTag(parser);
            if (event != XmlPullParser.START_TAG) {
                throw new XmlEncodeException(parser, "Expecting xml state START_TAG but found: "
                        + XMLUtil.toEventName(parser.getEventType()));
            }
            if (PackageBlock.TAG_resources.equals(parser.getName())) {
                parser.next();
            } else if (documentStarted) {
                throw new XmlEncodeException(parser, "Expecting <resources> tag but found: " + parser.getName());
            }
            try {
                while (XMLUtil.ensureStartTag(parser) == XmlPullParser.START_TAG) {
                    XMLElement element = XMLElement.parseElement(parser);
                    if (!isCommentTag(element)) {
                        encodeEntry(element, typeBlock);
                    }
                }
            } catch (XmlEncodeException e) {
                throw new XmlEncodeException(parser, e.getMessage());
            }
            IOUtil.close(parser);
        }
        public void encodeEntry(XMLElement entryElement, TypeBlock typeBlock) throws IOException {
            Entry entry = typeBlock.getOrCreateDefinedEntry(
                    entryElement.getAttributeValue(ATTR_name));
            if (entry == null) {
                throw new XmlEncodeException("Undefined entry name: " + entryElement.getDebugText());
            }
            if (isBag(entryElement)) {
                encodeBag(entryElement, entry);
            } else {
                encodeScalar(entryElement, entry);
            }
        }
        public void encodeScalar(XMLElement element, Entry entry) throws IOException {
            entry.ensureComplex(false);
            if (isTypeId(element)) {
                encodeScalarId(element, entry);
            } else {
                encodeScalarAny(element, entry);
            }
            checkVisibility(entry);
        }

        public void encodeBag(XMLElement element, Entry entry) throws IOException {
            entry.ensureComplex(true);
            // A later definition replaces an earlier one instead of adding to it
            entry.getResTableMapEntry().setParentId(0);
            entry.getResValueMapArray().clear();
            BAG_ROOT_ATTRIBUTE.encode(element, entry);
            Iterator<? extends XMLElement> childes = element.getElements();
            while (childes.hasNext()) {
                BAG_CHILD.encode(childes.next(), entry);
            }
            ResTableMapEntry resTableMapEntry = entry.getResTableMapEntry();
            if (resTableMapEntry != null) {
                resTableMapEntry.sortIfStyle();
            }
            checkVisibility(entry);
        }
        // Tags that keep a comment apart from the next resource, and do not declare anything
        private boolean isCommentTag(XMLElement element) {
            return "skip".equals(element.getName()) || "eat-comment".equals(element.getName());
        }
        private boolean isBag(XMLElement element) {
            String tag = element.getName();
            if ("string".equals(tag)) {
                return false;
            }
            if (element.hasChildElements()) {
                return true;
            }
            boolean isBagTag = TypeString.isTypeArray(tag)
                    || TypeString.isTypeStyle(tag)
                    || TypeString.isTypePlurals(tag)
                    || TypeString.isTypeAttr(tag)
                    || element.hasAttribute(ATTR_parent)
                    || hasFormats(element);
            // White space between the tags is no value
            return isBagTag && StringsUtil.isBlank(element.getTextContent());
        }
        private void encodeScalarId(XMLElement element, Entry entry) throws IOException {
            if (!element.hasTextNode()) {
                entry.setDataAsBoolean(false);
            } else {
                encodeScalarAny(element, entry);
            }
            ValueHeader header = entry.getHeader();
            header.setPublic(true);
            header.setWeak(true);
        }
        private void encodeScalarAny(XMLElement element, Entry entry) throws IOException {
            ResValue resValue = entry.getResValue();
            if (element.hasChildElements()) {
                resValue.setDataAsString(StyleDocument.copyInner(element));
                return;
            }
            String text = element.getTextContent();
            AttributeDataFormat dataFormat = AttributeDataFormat.fromDataTypeName(
                    element.getAttributeValue(ATTR_type));
            if (dataFormat == null) {
                dataFormat = AttributeDataFormat.fromDataTypeName(element.getName());
                if (dataFormat != AttributeDataFormat.STRING) {
                    dataFormat = null;
                }
            }
            EncodeResult encodeResult = encodeReference(entry.getPackageBlock(), text, dataFormat);
            if (encodeResult == null) {
                // Only the text of a string keeps the white space around it
                String value = dataFormat == AttributeDataFormat.STRING ? text : text.trim();
                encodeResult = ValueCoder.encode(value, dataFormat);
                if (encodeResult == null && dataFormat != null
                        && !dataFormat.contains(DataType.STRING)) {
                    throw new XmlEncodeException("Invalid value: " + element);
                }
            }
            if (encodeResult != null) {
                if (encodeResult.isError()) {
                    throw new XmlEncodeException(encodeResult.getError()+ ": " + element.getDebugText());
                }
                resValue.setData(encodeResult);
            } else {
                resValue.setDataAsString(XmlSanitizer.unEscapeUnQuote(text));
            }
        }
        private boolean isTypeId(XMLElement element) {
            if (element.hasChildElements()) {
                return false;
            }
            return TypeString.isTypeId(element.getName());
        }
        private void checkVisibility(Entry entry) {
            ValueHeader valueHeader = entry.getHeader();
            if (valueHeader == null) {
                return;
            }
            TypeBlock typeBlock = entry.getTypeBlock();
            if (typeBlock == null) {
                return;
            }
            if (typeBlock.isTypeAttr() || typeBlock.isTypeId()) {
                valueHeader.setPublic(true);
            }
        }

        public XmlCoderLogger getLogger() {
            return xmlCoder.getSetting().getLogger();
        }
        private void logMessage(String message) {
            XmlCoderLogger logger = getLogger();
            if (logger != null) {
                logger.logMessage("Decoding", message);
            }
        }
        private void logVerbose(String message) {
            XmlCoderLogger logger = getLogger();
            if (logger != null) {
                logger.logMessage("Decoding", message);
            }
        }
    }
    public static class BagChild {

        private final ValuesXml valuesXml;

        public BagChild(ValuesXml valuesXml) {
            this.valuesXml = valuesXml;
        }
        public XmlStringDecoder getStringDecoder() {
            return valuesXml.getStringDecoder();
        }
        public void encode(XMLElement child, Entry entry) throws IOException {
            ChildType childType = ChildType.getType(child);
            if (childType == null) {
                throw new XmlEncodeException("Unknown child bag: " + child.getDebugText());
            }
            switch (childType) {
                case ATTR:
                    encodeAttr(child, entry);
                    break;
                case ARRAY:
                    encodeArray(child, entry);
                    break;
                case PLURAL:
                    encodePlural(child, entry);
                    break;
                case STYLE:
                    encodeStyle(child, entry);
                    break;
            }
        }
        public int decode(XmlSerializer serializer, Entry entry) throws IOException {
            ChildType childType = ChildType.getType(entry);
            switch (childType) {
                case ATTR:
                    return decodeAttr(serializer, entry);
                case ARRAY:
                    return decodeArray(serializer, entry);
                case PLURAL:
                    return decodePlural(serializer, entry);
                case STYLE:
                    return decodeStyle(serializer, entry);
            }
            return 0;
        }
        public int decodeAttr(XmlSerializer serializer, Entry entry) throws IOException {
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();

            ResValueMap formatsMap = mapEntry.getByType(AttributeType.FORMATS);
            AttributeDataFormat bagType = AttributeDataFormat.typeOfBag(formatsMap.getData());

            int childCount = 0;
            for (ResValueMap valueMap : mapEntry) {
                AttributeType attributeType = valueMap.getAttributeType();
                if (attributeType != null) {
                    continue;
                }
                assert bagType != null;
                startTag(serializer, bagType.getName());
                serializer.attribute(null, ATTR_name, valueMap.decodeName());
                serializer.attribute(null, ATTR_value, valueMap.decodeValue());
                endTag(serializer, bagType.getName());
                childCount++;
            }
            return childCount;
        }
        public int decodePlural(XmlSerializer serializer, Entry entry) throws IOException {
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            ResValueMapArray mapArray = mapEntry.getValue();
            int childCount = 0;
            Iterator<ResValueMap> iterator = mapArray.iterator();
            while (iterator.hasNext()) {
                ResValueMap valueMap = iterator.next();
                AttributeType attributeType = valueMap.getAttributeType();
                if (attributeType == null) {
                    continue;
                }
                startTag(serializer, TAG_item);
                serializer.attribute(null, ATTR_quantity, attributeType.getName());
                if (valueMap.getDataType() == DataType.STRING) {
                    getStringDecoder().serializeText(valueMap.getDataAsPoolString(), serializer);
                } else {
                    valueMap.serializeText(serializer);
                }
                endTag(serializer, TAG_item);
                childCount++;
            }
            return childCount;
        }
        public int decodeStyle(XmlSerializer serializer, Entry entry) throws IOException {
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            ResValueMapArray mapArray = mapEntry.getValue();
            int childCount = 0;
            Iterator<ResValueMap> iterator = mapArray.iterator();
            while (iterator.hasNext()) {
                ResValueMap valueMap = iterator.next();
                startTag(serializer, TAG_item);
                String name = valueMap.decodeName(true);
                boolean escapeValue = false;
                if (name == null) {
                    name = ValueCoder.decodeUnknownNameId(valueMap.getNameId());
                    escapeValue = true;
                }
                serializer.attribute(null, ATTR_name, name);

                if (valueMap.getDataType() == DataType.STRING) {
                    getStringDecoder().serializeText(valueMap.getDataAsPoolString(), serializer);
                } else {
                    valueMap.serializeText(serializer, escapeValue);
                }

                endTag(serializer, TAG_item);
                childCount ++;
            }
            return childCount;
        }
        public int decodeArray(XmlSerializer serializer, Entry entry) throws IOException {
            boolean escapeValues = "array".equals(entry.getXmlTag());
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            ResValueMapArray mapArray = mapEntry.getValue();
            int childCount = 0;
            Iterator<ResValueMap> iterator = mapArray.iterator();
            while (iterator.hasNext()) {
                ResValueMap valueMap = iterator.next();
                startTag(serializer, TAG_item);
                if (valueMap.getDataType() == DataType.STRING) {
                    getStringDecoder().serializeText(valueMap.getDataAsPoolString(), serializer);
                } else {
                    valueMap.serializeText(serializer, escapeValues);
                }
                endTag(serializer, TAG_item);
                childCount ++;
            }
            return childCount;
        }
        public void encodeAttr(XMLElement child, Entry entry) throws IOException {
            AttributeDataFormat dataFormat = AttributeDataFormat.fromBagTypeName(child.getName());
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();
            ResValueMap formats = mapArray.getOrCreateType(AttributeType.FORMATS);
            formats.addAttributeTypeFormat(dataFormat);
            ResValueMap valueMap = mapArray.createNext();
            XMLAttribute attribute = child.getAttribute(ATTR_name);

            ResourceEntry resourceEntry = valueMap.encodeIdName(attribute.getPrefix(),
                    attribute.getDataAsString());
            if (resourceEntry == null) {
                throw new XmlEncodeException("Unknown " + dataFormat.getName()
                        + " name: " + child.getDebugText());
            }

            EncodeResult encodeResult = ValueCoder.encode(getValue(child));
            if (encodeResult == null) {
                // TODO: unbelievable! we always expect INT/HEX on enum/flags lets throw exception to see
                throw new XmlEncodeException("Unexpected value: " + child.getDebugText());
            }
            if (encodeResult.isError()) {
                throw new XmlEncodeException(encodeResult.getError() + ": " + child.getDebugText());
            }
            valueMap.setData(encodeResult);
            entry.getHeader().setPublic(true);
        }
        public void encodeArray(XMLElement child, Entry entry) throws IOException {
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();

            ResValueMap valueMap = mapArray.createNext();
            valueMap.setArrayIndex();

            if (!child.hasChildElements()) {
                String text = child.getTextContent();
                AttributeDataFormat dataFormat = getParentArrayType(child);
                EncodeResult encodeResult = encodeReference(entry.getPackageBlock(), text, dataFormat);
                if (encodeResult == null) {
                    String value = dataFormat == AttributeDataFormat.INTEGER ? text.trim() : text;
                    encodeResult = ValueCoder.encode(value, dataFormat);
                }
                if (encodeResult != null) {
                    if (encodeResult.isError()) {
                        throw new XmlEncodeException("Unexpected array value: " + child.getDebugText());
                    }
                    valueMap.setData(encodeResult);
                } else {
                    valueMap.setDataAsString(XmlSanitizer.unEscapeUnQuote(text));
                }
            } else {
                valueMap.setDataAsString(StyleDocument.copyInner(child));
            }
        }
        private void startTag(XmlSerializer serializer, String name) throws IOException {
            XmlDecodeUtil.bagIndent(serializer);
            serializer.startTag(null, name);
        }
        private void endTag(XmlSerializer serializer, String name) throws IOException {
            serializer.endTag(null, name);
        }
        private AttributeDataFormat getParentArrayType(XMLElement child) {
            XMLElement parent = child.getParentElement();
            if (parent == null) {
                return null;
            }
            String name = parent.getName();
            int i = name.indexOf('-');
            if (i < 0) {
                return null;
            }
            name = name.substring(0, i);
            return AttributeDataFormat.fromDataTypeName(name);
        }
        public void encodePlural(XMLElement child, Entry entry) throws IOException {
            AttributeType attributeType = AttributeType.fromName(
                    child.getAttributeValue(ATTR_quantity));
            if (attributeType == null) {
                throw new XmlEncodeException("Failed to get attribute '"
                        + ATTR_quantity + "'" + child.getDebugText());
            }
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();
            ResValueMap valueMap = mapArray.createNext();
            valueMap.setAttributeType(attributeType);

            if (!child.hasChildElements()) {
                String text = child.getTextContent();
                EncodeResult encodeResult = ValueCoder.encodeStringReference(entry.getPackageBlock(), text);
                if (encodeResult == null) {
                    encodeResult = ValueCoder.encode(text, AttributeDataFormat.STRING);
                }
                if (encodeResult != null) {
                    if (encodeResult.isError()) {
                        throw new XmlEncodeException(encodeResult.getError() + ": " + child.getDebugText());
                    }
                    valueMap.setData(encodeResult);
                } else {
                    valueMap.setDataAsString(XmlSanitizer.unEscapeUnQuote(text));
                }
            } else {
                valueMap.setDataAsString(StyleDocument.copyInner(child));
            }
        }
        public void encodeStyle(XMLElement child, Entry entry) throws IOException {
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();

            ResValueMap valueMap = mapArray.createNext();
            EncodeResult encodeResult = valueMap.encodeStyle(child);
            if (encodeResult.isError()) {
                throw new XmlEncodeException(encodeResult.getError() + ": " + child.getDebugText());
            }
        }
        private String getValue(XMLElement element) {
            String value = element.getAttributeValue(ATTR_value);
            if (value == null) {
                value = element.getTextContent();
                if (value != null) {
                    value = value.trim();
                }
            }
            return value;
        }
    }
    public static class BagRootAttribute {
        public void decode(XmlSerializer serializer, Entry entry) throws IOException {
            decodeParent(serializer, entry);
            decodeAttrTypes(serializer, entry);
        }
        public void decodeAttrTypes(XmlSerializer serializer, Entry entry) throws IOException {
            if (!entry.getTypeBlock().isTypeAttr()) {
                return;
            }
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            ResValueMapArray mapArray = mapEntry.getValue();
            Iterator<ResValueMap> iterator = mapArray.iterator();
            while (iterator.hasNext()) {
                ResValueMap valueMap = iterator.next();
                AttributeType attributeType = valueMap.getAttributeType();
                if (attributeType == null) {
                    continue;
                }
                boolean ignore_empty = mapArray.size() > 1;
                valueMap.serializeAttribute(serializer,
                        attributeType.getName(), ignore_empty);
            }
        }
        public void decodeParent(XmlSerializer serializer, Entry entry) throws IOException {
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            String parent = mapEntry.decodeParentId();
            if (parent != null) {
                serializer.attribute(null, ATTR_parent, parent);
                return;
            }
            if (mapEntry.isStyle()) {
                if (mapEntry.childesCount() == 0 ||
                        entry.getName().indexOf('.') > 0 ||
                        entry.getResourceEntry().getConfigsCount() > 1) {
                    serializer.attribute(null, ATTR_parent, "");
                }
            }
        }
        public void encode(XMLElement element, Entry entry) throws IOException {
            Iterator<? extends XMLAttribute> attributes = element.getAttributes();
            while (attributes.hasNext()) {
                XMLAttribute xmlAttribute = attributes.next();
                if (!isToolsAttribute(xmlAttribute)) {
                    encode(xmlAttribute, entry);
                }
            }
            encodeImpliedParent(element, entry);
            if (TypeString.isTypeAttr(element.getName()) && !element.hasChildElements() && !hasFormats(element)) {
                encodeFormats(AttributeDataFormat.ANY.getName(), entry);
            }
        }
        public void encode(XMLAttribute xmlAttribute, Entry entry) throws IOException {
            if (xmlAttribute.getPrefix() != null) {
                throw new XmlEncodeException("Unknown root attribute: " + xmlAttribute.getDebugText());
            }
            encode(xmlAttribute.getName(false),
                    xmlAttribute.getDataAsString(false), entry);
        }
        public void encode(String name, String value, Entry entry) throws IOException {
            if (name.equals(ATTR_name)) {
                encodeName(value, entry);
            } else if (name.equals(ATTR_parent)) {
                encodeParent(value, entry);
            } else if (name.equals(ATTR_formats) || name.equals(ATTR_format)) {
                encodeFormats(value, entry);
            } else {
                AttributeType attributeType = AttributeType.fromName(name);
                if (attributeType != null) {
                    encodeType(attributeType, value, entry);
                } else {
                    // TODO: what could be ?
                }
            }
        }
        public void encodeType(AttributeType attributeType, String value, Entry entry) throws IOException {
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();
            ResValueMap valueMap = mapArray.getOrCreateType(attributeType);
            EncodeResult encodeResult = ValueCoder.encodeReference(entry.getPackageBlock(), value);
            if (encodeResult != null) {
                if (encodeResult.isError()) {
                    throw new XmlEncodeException(encodeResult.getError());
                }
                valueMap.setData(encodeResult);
                return;
            }
            encodeResult = ValueCoder.encode(value);
            if (encodeResult != null) {
                if (encodeResult.isError()) {
                    throw new XmlEncodeException(encodeResult.getError());
                }
                valueMap.setData(encodeResult);
                return;
            }
            // TODO: will never reach here, we are expecting min, max and l10n only
            value = XmlSanitizer.unEscapeUnQuote(value);
            valueMap.setDataAsString(value);
        }
        public void encodeFormats(String value, Entry entry) {
            entry.ensureComplex(true);
            ResValueMapArray mapArray = entry.getResValueMapArray();
            ResValueMap valueMap = mapArray.getOrCreateType(AttributeType.FORMATS);
            // TODO: validate unknown formats
            AttributeDataFormat[] dataFormats = AttributeDataFormat.parseValueTypes(value);
            valueMap.setData(AttributeDataFormat.sum(dataFormats));
        }
        public void encodeParent(String value, Entry entry) throws IOException {
            if (value.length() == 0) {
                return;
            }
            EncodeResult parent = ValueCoder.encodeUnknownResourceId(value);
            if (parent == null) {
                parent = ValueCoder.encodeReference(entry.getPackageBlock(), toStyleReference(value));
            }
            if (parent == null) {
                throw new XmlEncodeException("Invalid style parent: '" + value + "'");
            }
            if (parent.isError()) {
                throw new XmlEncodeException(parent.getError());
            }
            entry.ensureComplex(true);
            entry.getResTableMapEntry().setParentId(parent.value);
        }
        // The parent can leave out the '@' and the type of a reference, as in "android:Theme"
        private static String toStyleReference(String parent) {
            char first = parent.charAt(0);
            if (first != '@' && first != '?') {
                parent = "@" + parent;
            }
            if (parent.indexOf('/') >= 0) {
                return parent;
            }
            int i = Math.max(parent.indexOf(':'), 0) + 1;
            return parent.substring(0, i) + "style/" + parent.substring(i);
        }
        /**
         * Without the attribute "parent", the parent of a style is the one its name continues, which is
         * "Theme" for "Theme.Dialog".
         * */
        private void encodeImpliedParent(XMLElement element, Entry entry) {
            int i = entry.getName().lastIndexOf('.');
            if (i <= 0 || !"style".equals(element.getName()) || element.hasAttribute(ATTR_parent)) {
                return;
            }
            ResourceEntry parent = entry.getPackageBlock()
                    .getResource(entry.getTypeName(), entry.getName().substring(0, i));
            if (parent != null) {
                entry.getResTableMapEntry().setParentId(parent.getResourceId());
            }
        }
        public void encodeName(String value, Entry entry) {
            if (entry.isDefined()) {
                return;
            }
            // TODO: confirm will never reach here

            if (value == null || value.length() == 0) {
                return;
            }
            entry.setName(value);
        }
    }
    enum ChildType{
        ATTR,
        ARRAY,
        PLURAL,
        STYLE;
        public static ChildType getType(XMLElement child) {
            String tag = child.getName(false);
            if (AttributeDataFormat.fromBagTypeName(tag) != null) {
                return ATTR;
            }
            if (!TAG_item.equals(tag)) {
                return null;
            }
            if (child.getAttribute(ATTR_name) != null) {
                return STYLE;
            }
            int count = 0;
            Iterator<? extends XMLAttribute> attributes = child.getAttributes();
            while (attributes.hasNext()) {
                if (!isToolsAttribute(attributes.next())) {
                    count ++;
                }
            }
            if (count == 0 || (count == 1 && child.getAttribute(ATTR_type) != null)) {
                return ARRAY;
            }

            AttributeType attributeType = AttributeType.fromName(
                    child.getAttributeValue(ATTR_quantity));
            if (attributeType != null && attributeType.isPlural()) {
                return PLURAL;
            }
            return STYLE;
        }
        public static ChildType getType(Entry entry) {
            ResTableMapEntry mapEntry = entry.getResTableMapEntry();
            if (mapEntry.isAttr()) {
                return ATTR;
            }
            if (mapEntry.isArray()) {
                return ARRAY;
            }
            if (mapEntry.isPlural()) {
                return PLURAL;
            }
            return STYLE;
        }
    }

    private static boolean isToolsAttribute(XMLAttribute attribute) {
        Namespace namespace = attribute.getNamespace();
        return namespace != null && Namespace.Util.URI_TOOLS.equals(namespace.getUri());
    }
    private static boolean hasFormats(XMLElement element) {
        return element.hasAttribute(ATTR_formats) || element.hasAttribute(ATTR_format);
    }
    private static EncodeResult encodeReference(PackageBlock packageBlock, String text,
                                                AttributeDataFormat dataFormat) {
        if (dataFormat == AttributeDataFormat.STRING) {
            return ValueCoder.encodeStringReference(packageBlock, text);
        }
        return ValueCoder.encodeReference(packageBlock, text);
    }

    public static XmlCoder getInstance() {
        if (sInstance != null) {
            return sInstance;
        }
        synchronized (XmlCoder.class) {
            if (sInstance == null) {
                sInstance = new XmlCoder();
            }
            return sInstance;
        }
    }

    static final String ATTR_name = "name";
    static final String ATTR_formats = "formats";
    // The name aapt uses
    static final String ATTR_format = "format";
    static final String ATTR_parent = "parent";
    static final String ATTR_quantity = "quantity";
    static final String ATTR_type = "type";
    static final String ATTR_value = "value";

    static final String TAG_item = "item";
}

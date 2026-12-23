package com.example.benefit.domain.collection.adapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * XML 응답(복지로)을 Map으로 읽는다. 자식 요소가 있으면 Map, 글만 있으면 String, 같은 이름의 자식이 여럿이면 List.
 * DTD·외부 엔티티는 막는다.
 */
final class XmlMaps {

    record Document(String root, Map<String, Object> content) {
    }

    private XmlMaps() {
    }

    /** @throws IllegalArgumentException XML이 아니거나 깨졌을 때(메시지에 응답 앞부분) */
    static Document parse(byte[] body) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            Element root = builder.parse(new ByteArrayInputStream(body)).getDocumentElement();
            Object content = read(root);
            return new Document(root.getTagName(), content instanceof Map<?, ?> ? cast(content) : Map.of());
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException("XML 응답을 읽지 못했어요: "
                    + SourceHttp.preview(new String(body, StandardCharsets.UTF_8)));
        }
    }

    /** 반복 요소 값(Map 하나 또는 List)을 Map 목록으로. 비어 있으면 빈 목록. */
    static List<Map<String, Object>> list(Object value) {
        List<Map<String, Object>> maps = new ArrayList<>();
        if (value instanceof Map<?, ?>) {
            maps.add(cast(value));
        } else if (value instanceof List<?> values) {
            for (Object item : values) {
                if (item instanceof Map<?, ?>) {
                    maps.add(cast(item));
                }
            }
        }
        return maps;
    }

    private static Object read(Element element) {
        Map<String, Object> children = new LinkedHashMap<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child) {
                children.merge(child.getTagName(), read(child), XmlMaps::append);
            }
        }
        return children.isEmpty() ? element.getTextContent().strip() : children;
    }

    @SuppressWarnings("unchecked")
    private static Object append(Object existing, Object added) {
        List<Object> values;
        if (existing instanceof List<?>) {
            values = (List<Object>) existing;
        } else {
            values = new ArrayList<>();
            values.add(existing);
        }
        values.add(added);
        return values;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object map) {
        return (Map<String, Object>) map;
    }
}

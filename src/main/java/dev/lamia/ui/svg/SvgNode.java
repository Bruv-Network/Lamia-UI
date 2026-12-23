package dev.lamia.ui.svg;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.jspecify.annotations.Nullable;

/** An element of an SVG file with its attributes, class rules and inline style merged, the later winning. */
final class SvgNode {

    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)}");
    private static final int DEEPEST = 256;

    final String tag;
    final Map<String, String> values = new HashMap<>();
    final List<SvgNode> children = new ArrayList<>();

    private SvgNode(String tag) {
        this.tag = tag;
    }

    @Nullable String get(String name) {
        return values.get(name);
    }

    /** Reads the file's root element; elements by {@code id} go into {@code ids}. No outside entity is loaded. */
    static SvgNode read(InputStream in, Map<String, SvgNode> ids) throws IOException {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        StringBuilder css = new StringBuilder();
        List<SvgNode> open = new ArrayList<>(), all = new ArrayList<>();
        try {
            XMLStreamReader xml = factory.createXMLStreamReader(in);
            while (xml.hasNext()) {
                switch (xml.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        if (open.size() == DEEPEST) throw new IOException("more than " + DEEPEST + " elements deep");
                        SvgNode node = new SvgNode(xml.getLocalName());
                        for (int i = 0; i < xml.getAttributeCount(); i++) {
                            node.values.put(xml.getAttributeLocalName(i), xml.getAttributeValue(i));
                        }
                        if (!open.isEmpty()) open.get(open.size() - 1).children.add(node);
                        open.add(node);
                        all.add(node);
                    }
                    case XMLStreamConstants.END_ELEMENT -> open.remove(open.size() - 1);
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (!open.isEmpty() && open.get(open.size() - 1).tag.equals("style")) css.append(xml.getText());
                    }
                    default -> {}
                }
            }
        } catch (XMLStreamException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (all.isEmpty() || !all.get(0).tag.equals("svg")) throw new IOException("not an <svg>");
        Map<String, Map<String, String>> rules = rules(css.toString());
        for (SvgNode node : all) {
            node.style(rules);
            if (node.get("id") != null) ids.putIfAbsent(node.get("id"), node);
        }
        return all.get(0);
    }

    /** Rules with a lone {@code tag}, {@code .class} or {@code #id} selector, what drawing programs write. */
    private static Map<String, Map<String, String>> rules(String css) {
        Map<String, Map<String, String>> out = new HashMap<>();
        Matcher rule = RULE.matcher(css.replaceAll("(?s)/\\*.*?\\*/", ""));
        while (rule.find()) {
            for (String selector : rule.group(1).split(",")) {
                declarations(rule.group(2), out.computeIfAbsent(selector.trim(), s -> new HashMap<>()));
            }
        }
        return out;
    }

    private static void declarations(String text, Map<String, String> into) {
        for (String declaration : text.split(";")) {
            int colon = declaration.indexOf(':');
            if (colon <= 0) continue;
            String value = declaration.substring(colon + 1).replace("!important", "").trim();
            into.put(declaration.substring(0, colon).trim(), value);
        }
    }

    private void style(Map<String, Map<String, String>> rules) {
        String classes = get("class"), id = get("id"), inline = get("style");
        if (!rules.isEmpty()) {
            values.putAll(rules.getOrDefault(tag, Map.of()));
            if (classes != null) {
                for (String name : classes.trim().split("\\s+")) values.putAll(rules.getOrDefault("." + name, Map.of()));
            }
            if (id != null) values.putAll(rules.getOrDefault("#" + id, Map.of()));
        }
        if (inline != null) declarations(inline, values);
    }
}

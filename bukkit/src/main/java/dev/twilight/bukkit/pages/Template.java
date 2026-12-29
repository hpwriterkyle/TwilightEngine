package dev.twilight.bukkit.pages;

import dev.twilight.protocol.HtmlTransfer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import java.util.*;
import java.util.regex.Pattern;

/** Parse trusted server templates once. Only generated callback names and display data cross the wire. */
record Template(String id, String html, String permission, int refresh, Set<String> aliases,
                Map<String, Button> buttons, Map<String, String> placeholders, Map<String, Target> targets) {
    record Button(String kind, String value, String permission, int cooldown) {}
    record Target(String icon, int slot) {}
    private static final Set<String> ACTIONS = Set.of("tw-close", "tw-refresh", "tw-open", "tw-command", "tw-message", "tw-action");
    private static final Pattern PAPI = Pattern.compile("%[A-Za-z0-9]+_[^%\\s<>]{1,128}%");

    static Template compile(String file, String source, boolean bridge) {
        require(!source.isBlank() && source.length() <= HtmlTransfer.MAX_CHARS, "empty or oversized HTML");
        var parser = Parser.htmlParser().setTrackErrors(16);
        var doc = Jsoup.parse(source, "", parser);
        doc.outputSettings().prettyPrint(false);
        require(parser.getErrors().stream().noneMatch(e -> e.getErrorMessage().toLowerCase(Locale.ROOT).contains("duplicate attribute")), "duplicate attribute");
        var pages = doc.select("tw-page");
        require(pages.size() <= (bridge ? 0 : 1), "only independent pages accept one tw-page");
        var meta = pages.isEmpty() ? new Element("tw-page") : pages.first();
        checkDeclaration(meta, Set.of("id", "type", "permission", "command", "refresh"));
        String id = meta.hasAttr("id") ? meta.attr("id") : file;
        require(bridge || validId(id), "invalid page id: " + id);
        require(!meta.hasAttr("type") || meta.attr("type").equals("screen"), "expected type=screen");
        String permission = permission(meta, "permission");
        int refresh = number(meta, "refresh", 0, 72000);
        require(refresh == 0 || refresh >= 5, "refresh must be zero or at least 5 ticks");
        var aliases = new HashSet<String>();
        if (meta.hasAttr("command")) for (String part : meta.attr("command").split(",", -1)) {
            String alias = part.strip();
            require(alias.matches("[a-z][a-z0-9_-]{0,31}") && !Set.of("twpage", "twui").contains(alias) && aliases.add(alias), "invalid or duplicate command: " + alias);
        }
        if (!pages.isEmpty()) meta.remove();
        var variables = new LinkedHashMap<String, String>();
        for (var data : doc.select("tw-data")) {
            checkDeclaration(data, Set.of("name", "provider", "value"));
            String name = data.attr("name"), value = data.attr("value");
            require(!bridge && name.matches("[a-zA-Z][a-zA-Z0-9_]{0,39}") && !Set.of("player", "server", "allowed", "trmenu").contains(name)
                    && data.attr("provider").equals("papi") && PAPI.matcher(value).matches() && variables.putIfAbsent(name, value) == null, "invalid tw-data: " + name);
            data.remove();
        }
        var buttons = new LinkedHashMap<String, Button>();
        var targets = new LinkedHashMap<String, Target>();
        for (Element element : doc.getAllElements()) {
            String tag = element.normalName();
            require(!tag.startsWith("tw-") && (!tag.startsWith("mc-") || tag.equals("mc-item")), "unknown element: " + tag);
            if (tag.equals("mc-item")) {
                element.tagName("item");
                if (element.hasAttr("size")) {
                    int size = number(element, "size", 16, 256);
                    require(size > 0, "invalid item size");
                    element.attr("style", element.attr("style") + ";width:" + size + "px;height:" + size + "px");
                    element.removeAttr("size");
                }
                require(!element.hasAttr("source") && !element.hasAttr("provider") && (element.hasAttr("id") || element.hasAttr(":id")), "mc-item requires id or :id");
            }
            if (!bridge && !tag.equals("script") && !tag.equals("style")) for (var node : element.textNodes()) {
                var matcher = PAPI.matcher(node.getWholeText());
                if (matcher.find()) node.text(matcher.replaceAll(m -> {
                    String name = "_p" + variables.size();
                    variables.put(name, m.group());
                    return "{{ " + name + " }}";
                }));
            }
            var attrs = element.attributes().asList().stream().map(Attribute::getKey)
                    .filter(key -> key.startsWith("tw-") || key.startsWith(":tw-")).toList();
            if (attrs.isEmpty()) continue;
            require(!element.hasAttr("@click") && !element.hasAttr("v-on:click"), "duplicate click handler");
            if (bridge) {
                require(attrs.size() == 1 && !element.hasAttr("data-id") && !element.hasAttr("data-action"), "invalid bridge attributes");
                String key = attrs.getFirst(), value = element.attr(key);
                Target target = switch (key) {
                    case "tw-trmenu-icon" -> { require(!value.isBlank(), "empty icon"); yield new Target(value, -1); }
                    case "tw-trmenu-slot" -> new Target("", number(element, key, -1, 53));
                    default -> throw new IllegalArgumentException("unsupported bridge attribute: " + key);
                };
                String name = "b" + targets.size();
                targets.put(name, target);
                element.attr("data-action", "trmenu").attr("data-id", name);
            } else {
                var actions = attrs.stream().filter(ACTIONS::contains).toList();
                require(actions.size() == 1 && attrs.stream().allMatch(k -> ACTIONS.contains(k) || k.equals("tw-permission") || k.equals("tw-cooldown")), "unknown or conflicting action: " + attrs);
                String key = actions.getFirst(), value = element.attr(key).strip();
                if (key.equals("tw-close") || key.equals("tw-refresh")) require(value.isEmpty(), "unexpected value: " + key);
                else require(!value.isEmpty() && value.length() <= 512 && value.chars().noneMatch(Character::isISOControl), "invalid value: " + key);
                if (key.equals("tw-open")) require(validId(value), "invalid target: " + value);
                if (key.equals("tw-command")) require(!value.startsWith("/") && !value.contains("{{") && !value.contains("%"), "use a fixed player command without /");
                if (key.equals("tw-action")) require(value.matches("[a-z][a-z0-9_.-]{0,47}:[a-z][a-z0-9_.-]{0,47}"), "expected plugin:action");
                String name = "a" + buttons.size();
                String node = permission(element, "tw-permission");
                buttons.put(name, new Button(key, value, node, number(element, "tw-cooldown", 0, 72000)));
                if (!node.isEmpty()) {
                    require(!element.hasAttr("v-if"), "nest v-if outside tw-permission");
                    element.attr("v-if", "allowed." + name);
                }
                element.attr("@click", "vellum.send('action',{name:'" + name + "'})");
            }
            attrs.forEach(element::removeAttr);
        }
        require(variables.size() <= 64 && buttons.size() <= 256 && targets.size() <= 128, "too many bindings");
        if (bridge) require(doc.select("#trmenu").size() == 1 && !targets.isEmpty(), "expected #trmenu and at least one icon/slot");
        String html = doc.outerHtml();
        new HtmlTransfer(html); // bounds after expansion
        return new Template(id, html, permission, refresh, Set.copyOf(aliases), Map.copyOf(buttons), Map.copyOf(variables), Map.copyOf(targets));
    }
    private static void checkDeclaration(Element e, Set<String> allowed) {
        require(e.childrenSize() == 0 && e.text().isBlank() && e.attributes().asList().stream().allMatch(a -> allowed.contains(a.getKey())), "invalid declaration: " + e.tagName());
    }
    private static boolean validId(String id) { return id.matches("[a-z][a-z0-9_-]{0,47}"); }
    private static int number(Element e, String name, int fallback, int max) {
        if (!e.hasAttr(name)) return fallback;
        String value = e.attr(name);
        require(value.matches("[0-9]{1,5}") && Integer.parseInt(value) <= max, "invalid " + name);
        return Integer.parseInt(value);
    }
    private static String permission(Element e, String key) {
        require(!e.hasAttr(key) || e.attr(key).matches("[A-Za-z0-9._*-]{1,128}"), "invalid permission");
        return e.attr(key);
    }
    private static void require(boolean ok, String message) { if (!ok) throw new IllegalArgumentException(message); }
}

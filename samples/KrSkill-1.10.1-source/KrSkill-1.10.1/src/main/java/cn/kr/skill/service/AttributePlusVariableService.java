package cn.kr.skill.service;

import org.bukkit.entity.Player;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.data.AttributeData;
import org.serverct.ersha.attribute.data.AttributeSource;
import org.serverct.ersha.attribute.data.AttributeVariableData;
import org.serverct.ersha.attribute.persistent.AttributePersistentData;
import org.serverct.ersha.attribute.persistent.AttributePersistentSource;

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small compatibility bridge for AttributePlus' private variable store. */
public final class AttributePlusVariableService {
    private static final String VARIABLE_FIELD = "variables";
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("%(?:ap|attributeplus)_([^%]+)%", Pattern.CASE_INSENSITIVE);

    private AttributePlusVariableService() {
    }

    public static Optional<Double> read(Player player, String variableName, String selector) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeVariableData variableData = data.getVariable();
            if (variableData != null) {
                Map<?, ?> variables = variables(variableData);
                if (variables.isEmpty()) {
                    // AttributePlus normally initializes this on join, but older builds may leave
                    // the variable map empty until fromDatabase() is called once.
                    variableData.fromDatabase(player);
                    variables = variables(variableData);
                }
                Object value = variables.get(variableName);
                if (value instanceof Number number) {
                    return Optional.of(number.doubleValue());
                }
            }
            // Do not treat AttributeData's regular attribute value as a variable value.
            // A missing variable must fall through to PlaceholderAPI in SkillCastService;
            // otherwise a regular/default value of 0 incorrectly blocks the cast.
            return Optional.empty();
        } catch (Throwable ignored) {
            // AttributePlus is a soft dependency for non-AP resource modes.
        }
        return Optional.empty();
    }

    /**
     * Resolves AttributePlus variables without calling its PlaceholderAPI expansion.
     * AttributePlus removes a variable from its map when getAttributeValue() is called,
     * so using that expansion for frequently refreshed actionbars loses live values.
     */
    public static String resolveVariables(Player player, String text) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        StringBuffer resolved = new StringBuffer();
        while (matcher.find()) {
            String expression = matcher.group(1);
            String variableName = expression;
            String selector = "";
            int separator = expression.indexOf(':');
            if (separator >= 0) {
                variableName = expression.substring(0, separator);
                selector = expression.substring(separator + 1);
            }
            separator = variableName.lastIndexOf('_');
            if (separator >= 0 && (variableName.endsWith("_min")
                    || variableName.endsWith("_max")
                    || variableName.endsWith("_random"))) {
                selector = variableName.substring(separator + 1);
                variableName = variableName.substring(0, separator);
            }
            Optional<Double> value = "mlnow".equalsIgnoreCase(variableName)
                    ? Optional.empty()
                    : readVariable(player, variableName.toLowerCase(Locale.ROOT), selector);
            if (value.isPresent()) {
                matcher.appendReplacement(resolved, Matcher.quoteReplacement(formatNumber(value.get())));
            } else {
                matcher.appendReplacement(resolved, Matcher.quoteReplacement(matcher.group()));
            }
        }
        matcher.appendTail(resolved);
        return resolved.toString();
    }

    private static Optional<Double> readVariable(Player player, String variableName, String selector) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeVariableData variableData = data.getVariable();
            if (variableData == null) {
                return Optional.empty();
            }
            Map<?, ?> values = variables(variableData);
            if (values.isEmpty()) {
                variableData.fromDatabase(player);
                values = variables(variableData);
            }
            Object value = values.get(variableName);
            return value instanceof Number number ? Optional.of(number.doubleValue()) : Optional.empty();
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    /** Read a combat stat total without consuming AP's live variable map. */
    public record BonusValue(String key, double value) {}
    public static Optional<BonusValue> readCombatBonus(Player player, String name, boolean placeholder, String selector) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            Map<?, ?> liveVariables = placeholder && data.getVariable() != null ? variables(data.getVariable()) : Map.of();
            return combatBonus(liveVariables, name, placeholder, selector,
                    org.serverct.ersha.attribute.AttributeFunctionKt::fromPlaceholderGetName, data::getAttributeValue);
        } catch (Throwable ignored) { return Optional.empty(); }
    }

    static Optional<BonusValue> combatBonus(Map<?, ?> liveVariables, String name, boolean placeholder, String selector,
            java.util.function.UnaryOperator<String> mapping, java.util.function.Function<String, Number[]> total) {
        Object variable = placeholder ? liveVariables.get(name) : null;
        if (variable instanceof Number number)
            return Optional.of(new BonusValue("variable:" + name.toLowerCase(Locale.ROOT), number.doubleValue()));
        String attribute = placeholder ? mapping.apply(name) : name;
        if (attribute == null || attribute.isBlank()) return Optional.empty();
        return selectedValue(total.apply(attribute), selector)
                .map(value -> new BonusValue("attribute:" + attribute.toLowerCase(Locale.ROOT), value));
    }

    private static Optional<Double> selectedValue(Number[] values, String selector) {
        if (values == null || values.length == 0) {
            return Optional.empty();
        }
        String normalizedSelector = selector == null ? "" : selector.toLowerCase(Locale.ROOT);
        int index = switch (normalizedSelector) {
            case "max", "max-zero" -> values.length - 1;
            default -> 0;
        };
        Number value = values[index];
        if (value == null) {
            return Optional.empty();
        }
        double result = value.doubleValue();
        if (normalizedSelector.endsWith("-zero")) {
            result = Math.max(0.0D, result);
        }
        return Optional.of(result);
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.4f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    public static void reload(Player player) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeVariableData variableData = data.getVariable();
            if (variableData != null) {
                variableData.fromDatabase(player);
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean write(Player player, String variableName, double value) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeVariableData variableData = data.getVariable();
            if (variableData == null) {
                return false;
            }
            Map<Object, Object> variables = variables(variableData);
            variables.put(variableName, value);
            variableData.saveToDatabase();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Removes the legacy KrSkill shadow variable when it is still present. */
    public static boolean remove(Player player, String variableName) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeVariableData variableData = data.getVariable();
            if (variableData == null) {
                return false;
            }
            Map<Object, Object> values = variables(variableData);
            if (!values.containsKey(variableName)) {
                return false;
            }
            values.remove(variableName);
            variableData.saveToDatabase();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Updates the configured AttributePlus source without creating a shadow variable. */
    public static boolean writeAttributeSource(Player player, String sourceName, double value) {
        return writeAttributeSource(player, sourceName, "", value);
    }

    public static boolean writeAttributeSource(Player player, String sourceName, String preferredAttributeName, double value) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeSourceTarget target = findSourceTarget(data, player, sourceName, preferredAttributeName);
            if (target == null) {
                return false;
            }
            Number[] current = target.attributes().get(target.attributeName());
            if (current == null || current.length == 0) {
                return false;
            }
            target.attributes().put(target.attributeName(), new Number[]{value, value});
            // Persistent sources keep a changed flag and are copied back into the
            // player's active source map on the next AttributePlus update tick.
            // Mark and apply the same source here so the value is not immediately
            // replaced by the old persistent snapshot.
            if (target.persistentSource() != null) {
                target.persistentSource().setAttributeSource(target.source());
                target.persistentSource().updateToPlayer(System.currentTimeMillis());
            }
            AttributeAPI.updateAttribute(player);
            Number[] updated = target.attributes().get(target.attributeName());
            return updated != null && updated.length > 0 && updated[0] != null
                    && Double.compare(updated[0].doubleValue(), value) == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static AttributeSourceTarget findSourceTarget(AttributeData data, Player player, String sourceName, String preferredAttributeName) {
        if (data == null || sourceName == null || sourceName.isBlank()) {
            return null;
        }

        // Persistent sources are also exposed through the central/API source maps.
        // Resolve the persistent wrapper first so a successful write is marked for
        // persistence instead of being overwritten by its next refresh.
        AttributePersistentSource persistent = findPersistentSource(data, player, sourceName);
        if (persistent != null && persistent.getAttribute() != null) {
            AttributeSourceTarget target = target(persistent.getAttribute(), sourceName, preferredAttributeName, persistent);
            if (target != null) {
                return target;
            }
        }

        // Prefer the explicitly configured source. This prevents a similarly named
        // attribute on an equipment source from being selected by accident.
        Map<String, AttributeSource> apiSources = data.getApiSourceAttribute();
        AttributeSource source = namedSource(apiSources, sourceName);
        AttributeSourceTarget target = target(source, sourceName, preferredAttributeName, null);
        if (target != null) {
            return target;
        }

        if (data.getCentral() != null) {
            source = data.getCentral().getAttributeSource(sourceName);
            target = target(source, sourceName, preferredAttributeName, null);
            if (target != null) {
                return target;
            }
            source = namedSource(data.getCentral().getAPISources(), sourceName);
            target = target(source, sourceName, preferredAttributeName, null);
            if (target != null) {
                return target;
            }
        }

        // A provider may expose the source under a generated/internal key. Only use
        // this as a last resort, after all explicitly named sources were checked.
        if (preferredAttributeName != null && !preferredAttributeName.isBlank() && data.getCentral() != null) {
            Set<AttributeSource> sources = new HashSet<>();
            sources.addAll(apiSources.values());
            sources.addAll(data.getCentral().getAPISources().values());
            sources.addAll(data.getCentral().getEquipmentSources().values());
            for (AttributeSource candidate : sources) {
                target = target(candidate, sourceName, preferredAttributeName, null);
                if (target != null) {
                    return target;
                }
            }
        }
        return null;
    }

    private static AttributePersistentSource findPersistentSource(AttributeData data, Player player, String sourceName) {
        AttributePersistentData persistentData = data.getPersistent();
        if (persistentData == null) {
            return null;
        }
        // Some AttributePlus versions load persistent sources lazily. Loading an
        // empty cache once makes the configured source visible to this bridge.
        if (persistentData.getPersistent().isEmpty() && player != null) {
            persistentData.fromDatabase(player);
        }
        AttributePersistentSource persistent = persistentData.getPersistentSource(sourceName);
        if (persistent != null) {
            return persistent;
        }
        for (Map.Entry<String, AttributePersistentSource> entry : persistentData.getPersistent().entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(sourceName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static AttributeSource namedSource(Map<String, AttributeSource> sources, String sourceName) {
        if (sources == null) {
            return null;
        }
        for (Map.Entry<String, AttributeSource> entry : sources.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(sourceName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static AttributeSourceTarget target(AttributeSource source, String sourceName,
                                                String preferredAttributeName,
                                                AttributePersistentSource persistentSource) {
        if (source == null || source.getAttributeValue() == null) {
            return null;
        }
        Map<String, Number[]> attributes = source.getAttributeValue();
        String attributeName = attributeName(attributes, sourceName, preferredAttributeName);
        return attributeName == null ? null : new AttributeSourceTarget(source, attributes, attributeName, persistentSource);
    }

    private static String attributeName(Map<String, Number[]> attributes, String sourceName, String preferredAttributeName) {
        String preferred = preferredAttributeName(attributes, preferredAttributeName);
        if (preferred != null) {
            return preferred;
        }
        if (attributes.containsKey(sourceName)) {
            return sourceName;
        }
        for (String name : attributes.keySet()) {
            if (name.equalsIgnoreCase(sourceName)) {
                return name;
            }
        }
        return attributes.size() == 1 ? attributes.keySet().iterator().next() : null;
    }

    private static String preferredAttributeName(Map<String, Number[]> attributes, String preferred) {
        if (preferred == null || preferred.isBlank()) {
            return null;
        }
        for (String name : attributes.keySet()) {
            if (name.equalsIgnoreCase(preferred)) {
                return name;
            }
        }
        return null;
    }

    private record AttributeSourceTarget(AttributeSource source, Map<String, Number[]> attributes,
                                         String attributeName, AttributePersistentSource persistentSource) {
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> variables(AttributeVariableData variableData) throws ReflectiveOperationException {
        Field field = AttributeVariableData.class.getDeclaredField(VARIABLE_FIELD);
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(variableData);
    }
}

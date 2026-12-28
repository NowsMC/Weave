package space.nows.weave.core.internal.apply;

import java.util.LinkedHashMap;
import java.util.Map;

final class ClassNames {
    private final Map<String, String> renames = new LinkedHashMap<>();

    void add(String from, String to) {
        renames.put(from, to);
    }

    String internal(String name) {
        String renamed = renames.get(name);
        return renamed != null ? renamed : descriptor(name);
    }

    String descriptor(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : renames.entrySet()) {
            result = result.replace("L" + entry.getKey() + ";", "L" + entry.getValue() + ";")
                    .replace("L" + entry.getKey() + "<", "L" + entry.getValue() + "<");
        }
        return result;
    }
}

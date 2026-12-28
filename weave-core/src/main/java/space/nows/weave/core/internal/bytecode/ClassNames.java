package space.nows.weave.core.internal.bytecode;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ClassNames {
    private final Map<String, String> renames = new LinkedHashMap<>();

    public void add(String from, String to) {
        renames.put(from, to);
    }

    public String internal(String name) {
        String renamed = renames.get(name);
        return renamed != null ? renamed : descriptor(name);
    }

    public String descriptor(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : renames.entrySet()) {
            result = result.replace("L" + entry.getKey() + ";", "L" + entry.getValue() + ";")
                    .replace("L" + entry.getKey() + "<", "L" + entry.getValue() + "<");
        }
        return result;
    }
}

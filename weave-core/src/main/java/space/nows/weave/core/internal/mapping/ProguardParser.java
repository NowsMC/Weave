package space.nows.weave.core.internal.mapping;

import java.util.Arrays;
import java.util.List;
import space.nows.weave.core.WeaveException;

public final class ProguardParser {
    private ProguardParser() {
    }

    public static MappingTable parse(List<String> lines) {
        MappingTable result = new MappingTable();
        for (int number = 1; number <= lines.size(); number++) {
            String line = lines.get(number - 1);
            if (!line.startsWith(" ") && !line.startsWith("#") && line.endsWith(":")) {
                int arrow = line.indexOf(" -> ");
                if (arrow < 0) {
                    throw malformed(number, line);
                }
                result.addClass(InternalNames.internal(line.substring(0, arrow)), InternalNames.internal(line.substring(arrow + 4,
                        line.length() - 1)));
            }
        }
        String owner = null;
        for (int number = 1; number <= lines.size(); number++) {
            String line = lines.get(number - 1);
            if (line.trim().isEmpty() || line.trim().startsWith("#")) {
                continue;
            }
            int arrow = line.indexOf(" -> ");
            if (arrow < 0) {
                throw malformed(number, line);
            }
            if (!line.startsWith(" ")) {
                owner = InternalNames.internal(line.substring(0, arrow));
                continue;
            }
            String left = line.substring(0, arrow).trim();
            String runtime = line.substring(arrow + 4).trim();
            left = left.replaceFirst("^(\\d+:)+", "");
            int space = left.indexOf(' ');
            if (space < 0) {
                throw malformed(number, line);
            }
            String type = left.substring(0, space);
            String member = left.substring(space + 1);
            int paren = member.indexOf('(');
            String name = paren < 0 ? member : member.substring(0, paren);
            if (name.indexOf('.') >= 0 || name.startsWith("<")) {
                continue;
            }
            if (paren >= 0 && member.indexOf(')', paren) < 0) {
                throw malformed(number, line);
            }
            String descriptor = javaType(type);
            if (paren >= 0) {
                StringBuilder parameters = new StringBuilder("(");
                String list = member.substring(paren + 1, member.indexOf(')'));
                if (!list.isEmpty()) {
                    for (String parameter : list.split(",")) {
                        parameters.append(javaType(parameter));
                    }
                }
                descriptor = parameters.append(')').append(descriptor).toString();
            }
            result.addMember(owner, name, descriptor, runtime);
        }
        return result;
    }

    private static WeaveException malformed(int number, String line) {
        return new WeaveException("Malformed ProGuard mapping at line " + number + ": " + line.trim());
    }

    private static String javaType(String type) {
        String element = type.trim();
        StringBuilder result = new StringBuilder();
        while (element.endsWith("[]")) {
            result.append('[');
            element = element.substring(0, element.length() - 2);
        }
        int primitive = Arrays.asList("boolean", "byte", "char", "short", "int", "long", "float", "double", "void")
                .indexOf(element);
        if (primitive >= 0) {
            return result.append("ZBCSIJFDV".charAt(primitive)).toString();
        }
        return result.append('L').append(InternalNames.internal(element)).append(';').toString();
    }
}

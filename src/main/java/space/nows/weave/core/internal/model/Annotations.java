package space.nows.weave.core.internal.model;

import org.apache.bcel.classfile.AnnotationElementValue;
import org.apache.bcel.classfile.AnnotationEntry;
import org.apache.bcel.classfile.ArrayElementValue;
import org.apache.bcel.classfile.ClassElementValue;
import org.apache.bcel.classfile.ElementValue;
import org.apache.bcel.classfile.ElementValuePair;
import org.apache.bcel.classfile.EnumElementValue;

import java.util.ArrayList;
import java.util.List;

public final class Annotations {
    private static final String PREFIX = "Lspace/nows/weave/";

    private final AnnotationEntry entry;

    private Annotations(AnnotationEntry entry) {
        this.entry = entry;
    }

    public static Annotations find(AnnotationEntry[] entries, String simpleName) {
        for (AnnotationEntry entry : entries) {
            if (entry.getAnnotationType().equals(PREFIX + simpleName + ";")) {
                return new Annotations(entry);
            }
        }
        return null;
    }

    private ElementValue value(String name) {
        for (ElementValuePair pair : entry.getElementValuePairs()) {
            if (pair.getNameString().equals(name)) {
                return pair.getValue();
            }
        }
        return null;
    }

    public String string(String name, String fallback) {
        ElementValue value = value(name);
        return value == null ? fallback : value.stringifyValue();
    }

    public int integer(String name, int fallback) {
        ElementValue value = value(name);
        return value == null ? fallback : Integer.parseInt(value.stringifyValue());
    }

    public boolean bool(String name) {
        ElementValue value = value(name);
        return value != null && Boolean.parseBoolean(value.stringifyValue());
    }

    public String enumName(String name, String fallback) {
        ElementValue value = value(name);
        return value == null ? fallback : ((EnumElementValue) value).getEnumValueString();
    }

    public List<String> classNames(String name) {
        List<String> result = new ArrayList<>();
        for (ElementValue element : elements(name)) {
            String descriptor = ((ClassElementValue) element).getClassString();
            if (descriptor.startsWith("L")) {
                result.add(descriptor.substring(1, descriptor.length() - 1).replace('/', '.'));
            }
        }
        return result;
    }

    private ElementValue[] elements(String name) {
        ElementValue value = value(name);
        if (value == null) {
            return new ElementValue[0];
        }
        return value instanceof ArrayElementValue
                ? ((ArrayElementValue) value).getElementValuesArray() : new ElementValue[] {value};
    }

    public List<String> strings(String name) {
        List<String> result = new ArrayList<>();
        for (ElementValue element : elements(name)) {
            result.add(element.stringifyValue());
        }
        return result;
    }

    public Annotations nested(String name) {
        ElementValue value = value(name);
        return value == null ? null : new Annotations(((AnnotationElementValue) value).getAnnotationEntry());
    }
}

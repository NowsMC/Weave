package space.nows.weave.core.internal.frame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Frame {
    static final String TOP = "top";
    static final String SECOND = "2nd";
    static final String NULL = "null";
    static final String UNINITIALIZED_THIS = "this?";

    String[] locals;
    final List<String> stack;

    Frame(String[] locals, List<String> stack) {
        this.locals = locals;
        this.stack = stack;
    }

    Frame copy() {
        return new Frame(locals.clone(), new ArrayList<>(stack));
    }

    void push(String type) {
        stack.add(type);
        if (type.equals("J") || type.equals("D")) {
            stack.add(SECOND);
        }
    }

    String pop() {
        return stack.remove(stack.size() - 1);
    }

    void pop(int slots) {
        for (int i = 0; i < slots; i++) {
            pop();
        }
    }

    void duplicate(int count, int depth) {
        int size = stack.size();
        List<String> top = new ArrayList<>(stack.subList(size - count, size));
        stack.addAll(size - count - depth, top);
    }

    void store(int slot, String type) {
        boolean wide = type.equals("J") || type.equals("D");
        int needed = slot + (wide ? 2 : 1);
        if (needed > locals.length) {
            int old = locals.length;
            locals = Arrays.copyOf(locals, needed);
            Arrays.fill(locals, old, needed, TOP);
        }

        if (slot > 0 && locals[slot].equals(SECOND)) {
            locals[slot - 1] = TOP;
        }
        int after = slot + (wide ? 2 : 1);
        if (after < locals.length && locals[after].equals(SECOND)) {
            locals[after] = TOP;
        }
        locals[slot] = type;
        if (wide) {
            locals[slot + 1] = SECOND;
        }
    }

    boolean merge(Frame other, TypeResolver types) {
        boolean changed = false;
        for (int i = 0; i < locals.length; i++) {
            String incoming = i < other.locals.length ? other.locals[i] : TOP;
            String merged = merge(locals[i], incoming, types);
            if (!merged.equals(locals[i])) {
                locals[i] = merged;
                changed = true;
            }
        }
        for (int i = 0; i < stack.size(); i++) {
            String merged = merge(stack.get(i), other.stack.get(i), types);
            if (!merged.equals(stack.get(i))) {
                stack.set(i, merged);
                changed = true;
            }
        }
        return changed;
    }

    private static String merge(String a, String b, TypeResolver types) {
        if (a.equals(b)) {
            return a;
        }
        if (a.equals(NULL) && b.startsWith("L")) {
            return b;
        }
        if (b.equals(NULL) && a.startsWith("L")) {
            return a;
        }
        if (a.startsWith("L") && b.startsWith("L")) {
            return "L" + types.commonSuperclass(a.substring(1), b.substring(1));
        }
        return TOP;
    }
}

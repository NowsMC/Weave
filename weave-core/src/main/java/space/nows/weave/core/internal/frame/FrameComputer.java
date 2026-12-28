package space.nows.weave.core.internal.frame;

import org.apache.bcel.Const;
import org.apache.bcel.classfile.Method;
import org.apache.bcel.classfile.Unknown;
import org.apache.bcel.generic.ATHROW;
import org.apache.bcel.generic.BranchInstruction;
import org.apache.bcel.generic.ClassGen;
import org.apache.bcel.generic.CodeExceptionGen;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.GotoInstruction;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionList;
import org.apache.bcel.generic.LineNumberGen;
import org.apache.bcel.generic.ObjectType;
import org.apache.bcel.generic.TargetLostException;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.MethodGen;
import org.apache.bcel.generic.ReturnInstruction;
import org.apache.bcel.generic.Select;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class FrameComputer {
    private final MethodGen method;
    private final ConstantPoolGen pool;
    private final TypeResolver types;
    private final Interpreter interpreter;
    private final Map<InstructionHandle, Frame> states = new HashMap<>();
    private final Deque<InstructionHandle> queue = new ArrayDeque<>();
    private final Set<InstructionHandle> targets = new LinkedHashSet<>();
    private int maxStack;
    private int maxLocals;

    private FrameComputer(MethodGen method, TypeResolver types) {
        this.method = method;
        this.pool = method.getConstantPool();
        this.types = types;
        this.interpreter = new Interpreter(pool, method.getClassName());
    }

    public static Method compute(MethodGen method, ClassGen owner, TypeResolver types) {
        try {
            return new FrameComputer(method, types).run(owner);
        } catch (WeaveException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new WeaveException("Cannot compute stack frames for " + method.getClassName() + "."
                    + method.getName() + method.getSignature() + ": " + e, e);
        }
    }

    private Method run(ClassGen owner) throws IOException {
        Frame initial = analyze(owner);
        removeUnreachable();
        method.getInstructionList().setPositions(true);
        method.setMaxStack(maxStack);
        method.setMaxLocals(maxLocals);
        byte[] table = encode(initial);
        if (table != null) {
            method.addCodeAttribute(new Unknown(pool.addUtf8("StackMapTable"), table.length, table,
                    pool.getConstantPool()));
        }
        return method.getMethod();
    }

    public static String[] localsBefore(MethodGen method, ClassGen owner, TypeResolver types,
                                        InstructionHandle point) {
        FrameComputer computer = new FrameComputer(method, types);
        computer.analyze(owner);
        Frame frame = computer.states.get(point);
        return frame == null ? null : frame.locals.clone();
    }

    public static String frameType(Type type) {
        return Interpreter.of(type);
    }

    private Frame analyze(ClassGen owner) {
        method.getInstructionList().setPositions(true);
        Frame initial = initialFrame(owner);
        maxLocals = initial.locals.length;
        flow(method.getInstructionList().getStart(), initial);
        while (!queue.isEmpty()) {
            step(queue.removeFirst());
        }
        return initial;
    }

    private Frame initialFrame(ClassGen owner) {
        List<String> locals = new ArrayList<>();
        if (!method.isStatic()) {
            boolean uninitialized = method.getName().equals(Const.CONSTRUCTOR_NAME)
                    && !owner.getClassName().equals("java.lang.Object");
            locals.add(uninitialized ? Frame.UNINITIALIZED_THIS : "L" + owner.getClassName().replace('.', '/'));
        }
        for (Type argument : method.getArgumentTypes()) {
            String type = Interpreter.of(argument);
            locals.add(type);
            if (argument.getSize() == 2) {
                locals.add(Frame.SECOND);
            }
        }
        String[] array = locals.toArray(new String[0]);
        int size = Math.max(array.length, method.getMaxLocals());
        String[] padded = Arrays.copyOf(array, size);
        Arrays.fill(padded, array.length, size, Frame.TOP);
        return new Frame(padded, new ArrayList<>());
    }

    private void flow(InstructionHandle to, Frame frame) {
        Frame known = states.get(to);
        if (known == null) {
            states.put(to, frame.copy());
        } else {
            if (known.stack.size() != frame.stack.size()) {
                throw new WeaveException("Inconsistent stack height at offset " + to.getPosition() + " in "
                        + method.getName());
            }
            if (!known.merge(frame, types)) {
                return;
            }
        }
        queue.add(to);
    }

    private void step(InstructionHandle handle) {
        Frame before = states.get(handle);
        for (CodeExceptionGen handler : method.getExceptionHandlers()) {
            if (covers(handler, handle)) {
                String thrown = handler.getCatchType() == null
                        ? "Ljava/lang/Throwable" : Interpreter.of(handler.getCatchType());
                Frame entry = new Frame(before.locals.clone(), new ArrayList<>());
                entry.push(thrown);
                targets.add(handler.getHandlerPC());
                flow(handler.getHandlerPC(), entry);
                maxStack = Math.max(maxStack, 1);
            }
        }

        Frame after = before.copy();
        interpreter.execute(handle, after);
        maxStack = Math.max(maxStack, Math.max(before.stack.size(), after.stack.size()));
        maxLocals = Math.max(maxLocals, after.locals.length);

        Instruction instruction = handle.getInstruction();
        if (instruction instanceof Select) {
            Select select = (Select) instruction;
            jump(select.getTarget(), after);
            for (InstructionHandle target : select.getTargets()) {
                jump(target, after);
            }
        } else if (instruction instanceof BranchInstruction) {
            jump(((BranchInstruction) instruction).getTarget(), after);
        }
        if (fallsThrough(instruction)) {
            if (handle.getNext() == null) {
                throw new WeaveException("Execution falls off the end of " + method.getName());
            }
            flow(handle.getNext(), after);
        }
    }

    private void jump(InstructionHandle target, Frame frame) {
        targets.add(target);
        flow(target, frame);
    }

    private static boolean fallsThrough(Instruction instruction) {
        return !(instruction instanceof GotoInstruction || instruction instanceof Select
                || instruction instanceof ReturnInstruction || instruction instanceof ATHROW);
    }

    private static boolean covers(CodeExceptionGen handler, InstructionHandle handle) {
        int position = handle.getPosition();
        return position >= handler.getStartPC().getPosition() && position <= handler.getEndPC().getPosition();
    }

    private void removeUnreachable() {
        InstructionList code = method.getInstructionList();
        InstructionHandle[] all = code.getInstructionHandles();
        if (states.size() == all.length) {
            return;
        }
        splitHandlers(all);
        for (int i = 0; i < all.length; i++) {
            if (states.containsKey(all[i])) {
                continue;
            }
            int end = i;
            while (end + 1 < all.length && !states.containsKey(all[end + 1])) {
                end++;
            }
            removeLineNumbers(all, i, end);
            try {
                code.delete(all[i], all[end]);
            } catch (TargetLostException e) {
                throw new WeaveException("Live code refers to dead code in " + method.getName(), e);
            }
            i = end;
        }
    }

    private void removeLineNumbers(InstructionHandle[] all, int from, int to) {
        for (LineNumberGen line : method.getLineNumbers()) {
            for (int i = from; i <= to; i++) {
                if (line.getInstruction() == all[i]) {
                    line.setInstruction(method.getInstructionList().getStart());
                    method.removeLineNumber(line);
                    break;
                }
            }
        }
    }

    private void splitHandlers(InstructionHandle[] all) {
        List<InstructionHandle[]> ranges = new ArrayList<>();
        List<ObjectType> catches = new ArrayList<>();
        for (CodeExceptionGen handler : method.getExceptionHandlers()) {
            InstructionHandle first = null;
            InstructionHandle last = null;
            for (InstructionHandle handle : all) {
                boolean live = covers(handler, handle) && states.containsKey(handle);
                if (live) {
                    first = first == null ? handle : first;
                    last = handle;
                } else if (first != null) {
                    ranges.add(new InstructionHandle[] {first, last, handler.getHandlerPC()});
                    catches.add(handler.getCatchType());
                    first = null;
                }
            }
            if (first != null) {
                ranges.add(new InstructionHandle[] {first, last, handler.getHandlerPC()});
                catches.add(handler.getCatchType());
            }
        }
        InstructionHandle entry = method.getInstructionList().getStart();
        for (CodeExceptionGen handler : method.getExceptionHandlers()) {
            handler.setStartPC(entry);
            handler.setEndPC(entry);
            handler.setHandlerPC(entry);
        }
        method.removeExceptionHandlers();
        for (int i = 0; i < ranges.size(); i++) {
            InstructionHandle[] range = ranges.get(i);
            method.addExceptionHandler(range[0], range[1], range[2], catches.get(i));
        }
    }

    private byte[] encode(Frame initial) throws IOException {
        TreeMap<Integer, Frame> frames = new TreeMap<>();
        for (InstructionHandle target : targets) {
            frames.put(target.getPosition(), states.get(target));
        }
        if (frames.isEmpty()) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(frames.size());
        int previous = -1;
        for (Map.Entry<Integer, Frame> entry : frames.entrySet()) {
            out.writeByte(Const.FULL_FRAME);
            out.writeShort(entry.getKey() - previous - 1);
            previous = entry.getKey();
            List<String> locals = compact(Arrays.asList(entry.getValue().locals));
            while (!locals.isEmpty() && locals.get(locals.size() - 1).equals(Frame.TOP)) {
                locals.remove(locals.size() - 1);
            }
            writeTypes(out, locals);
            writeTypes(out, compact(entry.getValue().stack));
        }
        return bytes.toByteArray();
    }

    private static List<String> compact(List<String> slots) {
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            String type = slots.get(i);
            entries.add(type.equals(Frame.SECOND) ? Frame.TOP : type);
            if (type.equals("J") || type.equals("D")) {
                i++;
            }
        }
        return entries;
    }

    private void writeTypes(DataOutputStream out, List<String> entries) throws IOException {
        out.writeShort(entries.size());
        for (String type : entries) {
            if (type.equals(Frame.TOP)) {
                out.writeByte(Const.ITEM_Bogus);
            } else if (type.equals("I")) {
                out.writeByte(Const.ITEM_Integer);
            } else if (type.equals("F")) {
                out.writeByte(Const.ITEM_Float);
            } else if (type.equals("D")) {
                out.writeByte(Const.ITEM_Double);
            } else if (type.equals("J")) {
                out.writeByte(Const.ITEM_Long);
            } else if (type.equals(Frame.NULL)) {
                out.writeByte(Const.ITEM_Null);
            } else if (type.equals(Frame.UNINITIALIZED_THIS)) {
                out.writeByte(Const.ITEM_InitObject);
            } else if (type.startsWith("U")) {
                out.writeByte(Const.ITEM_NewObject);
                out.writeShort(Integer.parseInt(type.substring(1, type.indexOf(':'))));
            } else {
                out.writeByte(Const.ITEM_Object);
                out.writeShort(pool.addClass(type.substring(1)));
            }
        }
    }
}

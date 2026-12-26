package space.nows.weave.core.internal.frame;

import org.apache.bcel.Const;
import org.apache.bcel.classfile.Constant;
import org.apache.bcel.classfile.ConstantClass;
import org.apache.bcel.classfile.ConstantDynamic;
import org.apache.bcel.classfile.ConstantNameAndType;
import org.apache.bcel.classfile.ConstantUtf8;
import org.apache.bcel.generic.CPInstruction;
import org.apache.bcel.generic.ConstantPoolGen;
import org.apache.bcel.generic.FieldInstruction;
import org.apache.bcel.generic.IINC;
import org.apache.bcel.generic.Instruction;
import org.apache.bcel.generic.InstructionHandle;
import org.apache.bcel.generic.InvokeInstruction;
import org.apache.bcel.generic.LocalVariableInstruction;
import org.apache.bcel.generic.MULTIANEWARRAY;
import org.apache.bcel.generic.NEWARRAY;
import org.apache.bcel.generic.Type;
import space.nows.weave.core.WeaveException;

final class Interpreter {
    private final ConstantPoolGen pool;
    private final String thisType;

    Interpreter(ConstantPoolGen pool, String thisClass) {
        this.pool = pool;
        this.thisType = "L" + thisClass.replace('.', '/');
    }

    static String of(Type type) {
        String signature = type.getSignature();
        switch (signature.charAt(0)) {
            case 'Z':
            case 'B':
            case 'C':
            case 'S':
            case 'I':
                return "I";
            case 'F':
            case 'J':
            case 'D':
                return signature;
            case 'L':
                return "L" + signature.substring(1, signature.length() - 1);
            default:
                return "L" + signature;
        }
    }

    private String className(Instruction instruction) {
        ConstantClass constant = (ConstantClass) pool.getConstant(((CPInstruction) instruction).getIndex());
        return utf8(constant.getNameIndex());
    }

    private String utf8(int index) {
        return ((ConstantUtf8) pool.getConstant(index)).getBytes();
    }

    private String constantType(Instruction instruction) {
        Constant constant = pool.getConstant(((CPInstruction) instruction).getIndex());
        switch (constant.getTag()) {
            case Const.CONSTANT_Integer: return "I";
            case Const.CONSTANT_Float: return "F";
            case Const.CONSTANT_Long: return "J";
            case Const.CONSTANT_Double: return "D";
            case Const.CONSTANT_String: return "Ljava/lang/String";
            case Const.CONSTANT_Class: return "Ljava/lang/Class";
            case Const.CONSTANT_MethodType: return "Ljava/lang/invoke/MethodType";
            case Const.CONSTANT_MethodHandle: return "Ljava/lang/invoke/MethodHandle";
            case Const.CONSTANT_Dynamic:
                ConstantNameAndType type =
                        (ConstantNameAndType) pool.getConstant(((ConstantDynamic) constant).getNameAndTypeIndex());
                return of(Type.getType(utf8(type.getSignatureIndex())));
            default:
                throw new WeaveException("Unsupported ldc constant tag " + constant.getTag());
        }
    }

    void execute(InstructionHandle handle, Frame frame) {
        Instruction instruction = handle.getInstruction();
        int opcode = instruction.getOpcode();
        if (instruction instanceof LocalVariableInstruction) {
            local((LocalVariableInstruction) instruction, frame);
            return;
        }
        switch (opcode) {
            case Const.NOP:
            case Const.GOTO:
            case Const.GOTO_W:
            case Const.RETURN:
            case Const.INEG:
            case Const.LNEG:
            case Const.FNEG:
            case Const.DNEG:
            case Const.I2B:
            case Const.I2C:
            case Const.I2S:
                break;
            case Const.ACONST_NULL:
                frame.push(Frame.NULL);
                break;
            case Const.ICONST_M1:
            case Const.ICONST_0:
            case Const.ICONST_1:
            case Const.ICONST_2:
            case Const.ICONST_3:
            case Const.ICONST_4:
            case Const.ICONST_5:
            case Const.BIPUSH:
            case Const.SIPUSH:
                frame.push("I");
                break;
            case Const.LCONST_0:
            case Const.LCONST_1:
                frame.push("J");
                break;
            case Const.FCONST_0:
            case Const.FCONST_1:
            case Const.FCONST_2:
                frame.push("F");
                break;
            case Const.DCONST_0:
            case Const.DCONST_1:
                frame.push("D");
                break;
            case Const.LDC:
            case Const.LDC_W:
            case Const.LDC2_W:
                frame.push(constantType(instruction));
                break;
            case Const.IALOAD:
            case Const.BALOAD:
            case Const.CALOAD:
            case Const.SALOAD:
                replace(frame, 2, "I");
                break;
            case Const.LALOAD:
                replace(frame, 2, "J");
                break;
            case Const.FALOAD:
                replace(frame, 2, "F");
                break;
            case Const.DALOAD:
                replace(frame, 2, "D");
                break;
            case Const.AALOAD: {
                frame.pop();
                String array = frame.pop();
                if (array.equals(Frame.NULL)) {
                    frame.push(Frame.NULL);
                } else {
                    String element = array.substring(2);
                    frame.push(element.startsWith("L")
                            ? element.substring(0, element.length() - 1) : "L" + element);
                }
                break;
            }
            case Const.IASTORE:
            case Const.FASTORE:
            case Const.AASTORE:
            case Const.BASTORE:
            case Const.CASTORE:
            case Const.SASTORE:
                frame.pop(3);
                break;
            case Const.LASTORE:
            case Const.DASTORE:
                frame.pop(4);
                break;
            case Const.POP:
            case Const.IFEQ:
            case Const.IFNE:
            case Const.IFLT:
            case Const.IFGE:
            case Const.IFGT:
            case Const.IFLE:
            case Const.IFNULL:
            case Const.IFNONNULL:
            case Const.TABLESWITCH:
            case Const.LOOKUPSWITCH:
            case Const.IRETURN:
            case Const.FRETURN:
            case Const.ARETURN:
            case Const.ATHROW:
            case Const.MONITORENTER:
            case Const.MONITOREXIT:
                frame.pop();
                break;
            case Const.POP2:
            case Const.IF_ICMPEQ:
            case Const.IF_ICMPNE:
            case Const.IF_ICMPLT:
            case Const.IF_ICMPGE:
            case Const.IF_ICMPGT:
            case Const.IF_ICMPLE:
            case Const.IF_ACMPEQ:
            case Const.IF_ACMPNE:
            case Const.LRETURN:
            case Const.DRETURN:
                frame.pop(2);
                break;
            case Const.DUP:
                frame.duplicate(1, 0);
                break;
            case Const.DUP_X1:
                frame.duplicate(1, 1);
                break;
            case Const.DUP_X2:
                frame.duplicate(1, 2);
                break;
            case Const.DUP2:
                frame.duplicate(2, 0);
                break;
            case Const.DUP2_X1:
                frame.duplicate(2, 1);
                break;
            case Const.DUP2_X2:
                frame.duplicate(2, 2);
                break;
            case Const.SWAP: {
                String first = frame.pop();
                String second = frame.pop();
                frame.stack.add(first);
                frame.stack.add(second);
                break;
            }
            case Const.IADD:
            case Const.ISUB:
            case Const.IMUL:
            case Const.IDIV:
            case Const.IREM:
            case Const.ISHL:
            case Const.ISHR:
            case Const.IUSHR:
            case Const.IAND:
            case Const.IOR:
            case Const.IXOR:
            case Const.FCMPL:
            case Const.FCMPG:
                replace(frame, 2, "I");
                break;
            case Const.FADD:
            case Const.FSUB:
            case Const.FMUL:
            case Const.FDIV:
            case Const.FREM:
                replace(frame, 2, "F");
                break;
            case Const.LADD:
            case Const.LSUB:
            case Const.LMUL:
            case Const.LDIV:
            case Const.LREM:
            case Const.LAND:
            case Const.LOR:
            case Const.LXOR:
                replace(frame, 4, "J");
                break;
            case Const.DADD:
            case Const.DSUB:
            case Const.DMUL:
            case Const.DDIV:
            case Const.DREM:
                replace(frame, 4, "D");
                break;
            case Const.LSHL:
            case Const.LSHR:
            case Const.LUSHR:
                replace(frame, 3, "J");
                break;
            case Const.LCMP:
            case Const.DCMPL:
            case Const.DCMPG:
                replace(frame, 4, "I");
                break;
            case Const.I2L:
                replace(frame, 1, "J");
                break;
            case Const.I2F:
                replace(frame, 1, "F");
                break;
            case Const.I2D:
                replace(frame, 1, "D");
                break;
            case Const.L2I:
            case Const.D2I:
                replace(frame, 2, "I");
                break;
            case Const.L2F:
            case Const.D2F:
                replace(frame, 2, "F");
                break;
            case Const.L2D:
                replace(frame, 2, "D");
                break;
            case Const.D2L:
                replace(frame, 2, "J");
                break;
            case Const.F2I:
                replace(frame, 1, "I");
                break;
            case Const.F2L:
                replace(frame, 1, "J");
                break;
            case Const.F2D:
                replace(frame, 1, "D");
                break;
            case Const.GETSTATIC:
                frame.push(of(((FieldInstruction) instruction).getFieldType(pool)));
                break;
            case Const.PUTSTATIC:
                frame.pop(((FieldInstruction) instruction).getFieldType(pool).getSize());
                break;
            case Const.GETFIELD:
                replace(frame, 1, of(((FieldInstruction) instruction).getFieldType(pool)));
                break;
            case Const.PUTFIELD:
                frame.pop(((FieldInstruction) instruction).getFieldType(pool).getSize() + 1);
                break;
            case Const.INVOKEVIRTUAL:
            case Const.INVOKESPECIAL:
            case Const.INVOKESTATIC:
            case Const.INVOKEINTERFACE:
            case Const.INVOKEDYNAMIC:
                invoke((InvokeInstruction) instruction, frame);
                break;
            case Const.NEW:
                frame.push("U" + handle.getPosition() + ":" + className(instruction));
                break;
            case Const.NEWARRAY:
                replace(frame, 1, "L" + ((NEWARRAY) instruction).getType().getSignature());
                break;
            case Const.ANEWARRAY: {
                String element = className(instruction);
                replace(frame, 1, element.startsWith("[") ? "L[" + element : "L[L" + element + ";");
                break;
            }
            case Const.MULTIANEWARRAY:
                replace(frame, ((MULTIANEWARRAY) instruction).getDimensions(), "L" + className(instruction));
                break;
            case Const.ARRAYLENGTH:
            case Const.INSTANCEOF:
                replace(frame, 1, "I");
                break;
            case Const.CHECKCAST:
                replace(frame, 1, "L" + className(instruction));
                break;
            default:
                throw new WeaveException("Unsupported opcode " + Const.getOpcodeName(opcode)
                        + " (jsr/ret are not valid in Java 7+ classes)");
        }
    }

    private static void replace(Frame frame, int slots, String type) {
        frame.pop(slots);
        frame.push(type);
    }

    private void local(LocalVariableInstruction instruction, Frame frame) {
        int slot = instruction.getIndex();
        if (instruction instanceof IINC) {
            return;
        }

        short canonical = instruction.getCanonicalTag();
        switch (canonical) {
            case Const.ILOAD: frame.push("I"); break;
            case Const.LLOAD: frame.push("J"); break;
            case Const.FLOAD: frame.push("F"); break;
            case Const.DLOAD: frame.push("D"); break;
            case Const.ALOAD: frame.push(frame.locals[slot]); break;
            case Const.ISTORE: frame.pop(); frame.store(slot, "I"); break;
            case Const.FSTORE: frame.pop(); frame.store(slot, "F"); break;
            case Const.LSTORE: frame.pop(2); frame.store(slot, "J"); break;
            case Const.DSTORE: frame.pop(2); frame.store(slot, "D"); break;
            case Const.ASTORE: frame.store(slot, frame.pop()); break;
            default: throw new WeaveException("Unknown local instruction " + instruction);
        }
    }

    private void invoke(InvokeInstruction instruction, Frame frame) {
        for (Type argument : instruction.getArgumentTypes(pool)) {
            frame.pop(argument.getSize());
        }
        int opcode = instruction.getOpcode();
        if (opcode != Const.INVOKESTATIC && opcode != Const.INVOKEDYNAMIC) {
            String receiver = frame.pop();
            if (opcode == Const.INVOKESPECIAL && instruction.getMethodName(pool).equals(Const.CONSTRUCTOR_NAME)) {
                initialize(frame, receiver);
            }
        }
        Type result = instruction.getReturnType(pool);
        if (!result.equals(Type.VOID)) {
            frame.push(of(result));
        }
    }

    private void initialize(Frame frame, String uninitialized) {
        String type = uninitialized.equals(Frame.UNINITIALIZED_THIS)
                ? thisType : "L" + uninitialized.substring(uninitialized.indexOf(':') + 1);
        for (int i = 0; i < frame.locals.length; i++) {
            if (frame.locals[i].equals(uninitialized)) {
                frame.locals[i] = type;
            }
        }
        frame.stack.replaceAll(value -> value.equals(uninitialized) ? type : value);
    }
}

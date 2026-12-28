package io.jcachedb.server.command;

import java.util.List;

/**
 * Typed execution outcome of a command before protocol serialization.
 */
public final class CommandResult {

    /** Wire category for a command result. */
    public enum Kind {
        SIMPLE_STRING,
        BULK_STRING,
        NIL,
        INTEGER,
        ARRAY,
        ERROR
    }

    private final Kind kind;
    private final String text;
    private final long integerValue;
    private final List<CommandResult> arrayValues;
    private final boolean closeAfter;

    private CommandResult(Kind kind, String text, long integerValue, List<CommandResult> arrayValues, boolean closeAfter) {
        this.kind = kind;
        this.text = text;
        this.integerValue = integerValue;
        this.arrayValues = arrayValues;
        this.closeAfter = closeAfter;
    }

    public static CommandResult ok() {
        return simpleString("OK");
    }

    public static CommandResult simpleString(String value) {
        return new CommandResult(Kind.SIMPLE_STRING, value, 0L, List.of(), false);
    }

    public static CommandResult simpleStringAndClose(String value) {
        return new CommandResult(Kind.SIMPLE_STRING, value, 0L, List.of(), true);
    }

    public static CommandResult bulkString(String value) {
        if (value == null) {
            return nil();
        }
        return new CommandResult(Kind.BULK_STRING, value, 0L, List.of(), false);
    }

    public static CommandResult nil() {
        return new CommandResult(Kind.NIL, null, 0L, List.of(), false);
    }

    public static CommandResult integer(long value) {
        return new CommandResult(Kind.INTEGER, null, value, List.of(), false);
    }

    public static CommandResult array(List<CommandResult> items) {
        return new CommandResult(Kind.ARRAY, null, 0L, List.copyOf(items), false);
    }

    public static CommandResult error(String message) {
        return new CommandResult(Kind.ERROR, message, 0L, List.of(), false);
    }

    public Kind getKind() {
        return kind;
    }

    public String getText() {
        return text;
    }

    public long getIntegerValue() {
        return integerValue;
    }

    public List<CommandResult> getArrayValues() {
        return arrayValues;
    }

    public boolean isCloseAfter() {
        return closeAfter;
    }

    /**
     * Renders this result in the human-readable Phase 2/3 text protocol format.
     *
     * @return single-line text representation
     */
    public String toTextProtocol() {
        return switch (kind) {
            case SIMPLE_STRING, BULK_STRING -> text;
            case NIL -> "NIL";
            case INTEGER -> String.valueOf(integerValue);
            case ERROR -> text.startsWith("-") ? text : "-ERR " + text;
            case ARRAY -> {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < arrayValues.size(); i++) {
                    if (i > 0) {
                        sb.append(' ');
                    }
                    sb.append(arrayValues.get(i).toTextProtocol());
                }
                yield sb.toString();
            }
        };
    }
}

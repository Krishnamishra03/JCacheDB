package io.jcachedb.persistence.aof;

import java.util.Arrays;
import java.util.List;

/**
 * Binary-safe append-only log entry representing one committed state mutation.
 *
 * @param sequence monotonic operation sequence number
 * @param command  uppercase command name (e.g. {@code SET}, {@code DEL}, {@code PEXPIREAT})
 * @param args     binary-safe command arguments
 */
public record AOFRecord(long sequence, String command, List<byte[]> args) {

    public AOFRecord {
        args = args.stream().map(b -> Arrays.copyOf(b, b.length)).toList();
    }

    @Override
    public List<byte[]> args() {
        return args.stream().map(b -> Arrays.copyOf(b, b.length)).toList();
    }
}

package io.jcachedb.persistence.aof;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Reads and verifies {@link AOFRecord}s from disk, detecting torn/partial trailing records
 * and CRC32 corruption safely during crash recovery.
 */
public final class AOFReader {

    /**
     * Outcome of reading an AOF file.
     *
     * @param records          valid records with {@code sequence > minSequence}
     * @param highestSequence  highest valid sequence observed
     * @param truncatedTail    {@code true} if a partial or corrupted trailing record was ignored
     */
    public record ReadResult(List<AOFRecord> records, long highestSequence, boolean truncatedTail) {
    }

    /**
     * Reads valid AOF records newer than {@code minSequence}.
     *
     * @param aofFile     path to the AOF file
     * @param minSequence skip records with sequence {@code <= minSequence} (already covered by snapshot)
     * @return read summary
     */
    public ReadResult read(Path aofFile, long minSequence) {
        if (!Files.exists(aofFile)) {
            return new ReadResult(List.of(), minSequence, false);
        }

        List<AOFRecord> records = new ArrayList<>();
        long highestSeq = minSequence;
        boolean truncated = false;

        try (DataInputStream dis = new DataInputStream(Files.newInputStream(aofFile))) {
            while (dis.available() > 0) {
                int bodyLength;
                try {
                    bodyLength = dis.readInt();
                } catch (EOFException e) {
                    truncated = true;
                    break;
                }
                if (bodyLength <= 0 || bodyLength > 64 * 1024 * 1024) {
                    truncated = true;
                    break;
                }
                byte[] body = new byte[bodyLength];
                long storedCrc;
                try {
                    dis.readFully(body);
                    storedCrc = dis.readLong();
                } catch (EOFException e) {
                    truncated = true;
                    break;
                }

                CRC32 crc = new CRC32();
                crc.update(body);
                if (crc.getValue() != storedCrc) {
                    truncated = true;
                    break;
                }

                AOFRecord record = decodeBody(body);
                if (record.sequence() > highestSeq) {
                    highestSeq = record.sequence();
                }
                if (record.sequence() > minSequence) {
                    records.add(record);
                }
            }
        } catch (IOException e) {
            truncated = true;
        }

        return new ReadResult(records, highestSeq, truncated);
    }

    private static AOFRecord decodeBody(byte[] body) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(body));
        long seq = in.readLong();
        int cmdLen = in.readInt();
        byte[] cmdBytes = new byte[cmdLen];
        in.readFully(cmdBytes);
        String command = new String(cmdBytes, StandardCharsets.UTF_8);

        int argCount = in.readInt();
        List<byte[]> args = new ArrayList<>(Math.min(argCount, 16));
        for (int i = 0; i < argCount; i++) {
            int argLen = in.readInt();
            byte[] arg = new byte[argLen];
            in.readFully(arg);
            args.add(arg);
        }
        return new AOFRecord(seq, command, args);
    }
}

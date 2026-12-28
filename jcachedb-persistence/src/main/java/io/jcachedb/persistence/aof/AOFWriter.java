package io.jcachedb.persistence.aof;

import io.jcachedb.persistence.PersistenceException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.CRC32;

/**
 * Appends binary-safe, length-framed, CRC32-protected {@link AOFRecord}s to disk
 * according to the configured {@link FsyncPolicy}.
 *
 * <p>Record format:
 * <pre>
 * [4 bytes] bodyLength
 * [8 bytes] sequence
 * [4 bytes] commandLength
 * [C bytes] commandUtf8
 * [4 bytes] argCount
 * Repeated argCount times:
 *   [4 bytes] argLength
 *   [A bytes] argBytes
 * [8 bytes] crc32Checksum (over body bytes)
 * </pre>
 */
public final class AOFWriter implements AutoCloseable {

    private final Path aofFile;
    private final FsyncPolicy fsyncPolicy;
    private final ReentrantLock writeLock = new ReentrantLock();
    private final AtomicLong sequenceGenerator = new AtomicLong(0L);
    private final FileOutputStream fileOut;
    private ScheduledExecutorService fsyncScheduler;

    public AOFWriter(Path aofFile, FsyncPolicy fsyncPolicy) {
        this(aofFile, fsyncPolicy, 0L);
    }

    public AOFWriter(Path aofFile, FsyncPolicy fsyncPolicy, long initialSequence) {
        this.aofFile = aofFile;
        this.fsyncPolicy = fsyncPolicy;
        this.sequenceGenerator.set(initialSequence);
        try {
            Path parent = aofFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            this.fileOut = new FileOutputStream(aofFile.toFile(), true);
        } catch (IOException e) {
            throw new PersistenceException("Failed to open AOF file: " + aofFile, e);
        }
        if (fsyncPolicy == FsyncPolicy.EVERY_SECOND) {
            this.fsyncScheduler = Executors.newSingleThreadScheduledExecutor(r ->
                    Thread.ofPlatform().daemon(true).name("jcachedb-aof-fsync").unstarted(r));
            this.fsyncScheduler.scheduleWithFixedDelay(this::syncQuietly, 1, 1, TimeUnit.SECONDS);
        }
    }

    /**
     * Appends a command record with the next monotonic sequence number.
     *
     * @param command uppercase command name
     * @param args    binary-safe arguments
     * @return assigned sequence number
     */
    public long append(String command, List<byte[]> args) {
        long seq = sequenceGenerator.incrementAndGet();
        appendRecord(new AOFRecord(seq, command, args));
        return seq;
    }

    /**
     * Writes an explicit {@link AOFRecord} with its given sequence number.
     *
     * @param record record to persist
     */
    public void appendRecord(AOFRecord record) {
        byte[] frame = encodeFrame(record);
        writeLock.lock();
        try {
            fileOut.write(frame);
            fileOut.flush();
            if (fsyncPolicy == FsyncPolicy.ALWAYS) {
                fileOut.getChannel().force(true);
            }
        } catch (IOException e) {
            throw new PersistenceException("Failed to append AOF record seq=" + record.sequence(), e);
        } finally {
            writeLock.unlock();
        }
    }

    public long getCurrentSequence() {
        return sequenceGenerator.get();
    }

    public Path getAofFile() {
        return aofFile;
    }

    private void syncQuietly() {
        writeLock.lock();
        try {
            fileOut.getChannel().force(true);
        } catch (IOException ignored) {
            // Best-effort periodic fsync; next write will surface persistent disk failures.
        } finally {
            writeLock.unlock();
        }
    }

    static byte[] encodeFrame(AOFRecord record) {
        try {
            ByteArrayOutputStream bodyOut = new ByteArrayOutputStream(128);
            DataOutputStream body = new DataOutputStream(bodyOut);
            body.writeLong(record.sequence());
            byte[] cmdBytes = record.command().getBytes(StandardCharsets.UTF_8);
            body.writeInt(cmdBytes.length);
            body.write(cmdBytes);
            List<byte[]> args = record.args();
            body.writeInt(args.size());
            for (byte[] arg : args) {
                body.writeInt(arg.length);
                body.write(arg);
            }
            body.flush();
            byte[] bodyBytes = bodyOut.toByteArray();

            CRC32 crc = new CRC32();
            crc.update(bodyBytes);

            ByteArrayOutputStream frameOut = new ByteArrayOutputStream(bodyBytes.length + 12);
            DataOutputStream frame = new DataOutputStream(frameOut);
            frame.writeInt(bodyBytes.length);
            frame.write(bodyBytes);
            frame.writeLong(crc.getValue());
            frame.flush();
            return frameOut.toByteArray();
        } catch (IOException e) {
            throw new PersistenceException("Failed to serialize AOF record", e);
        }
    }

    @Override
    public void close() {
        if (fsyncScheduler != null) {
            fsyncScheduler.shutdownNow();
        }
        writeLock.lock();
        try {
            fileOut.getChannel().force(true);
            fileOut.close();
        } catch (IOException ignored) {
            // Ignore close failures during shutdown.
        } finally {
            writeLock.unlock();
        }
    }
}

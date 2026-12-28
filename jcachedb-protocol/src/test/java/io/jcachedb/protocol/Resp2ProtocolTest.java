package io.jcachedb.protocol;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Resp2ProtocolTest {

    private final ProtocolEncoder encoder = new ProtocolEncoder();
    private final ProtocolDecoder decoder = new ProtocolDecoder();

    @Test
    void shouldRoundTripAllSevenResp2DataTypes() throws IOException {
        byte[] binary = new byte[]{0x00, 0x01, '\r', '\n', (byte) 0xFF};
        List<RespValue> values = List.of(
                new RespValue.SimpleString("OK"),
                new RespValue.Error("ERR something failed"),
                new RespValue.Integer(-42L),
                new RespValue.BulkString(binary),
                RespValue.NullBulkString.INSTANCE,
                new RespValue.Array(List.of(
                        new RespValue.BulkString("SET".getBytes(StandardCharsets.UTF_8)),
                        new RespValue.BulkString("key".getBytes(StandardCharsets.UTF_8)),
                        new RespValue.BulkString(binary)
                )),
                RespValue.NullArray.INSTANCE
        );

        for (RespValue original : values) {
            byte[] encoded = encoder.encode(original);
            RespValue decoded = decoder.decode(new ByteArrayInputStream(encoded));
            assertThat(decoded).isEqualTo(original);
        }
    }

    @Test
    void shouldEncodeExactRedisCliCompatibleWireBytes() {
        assertThat(new String(encoder.encode(Response.ok()), StandardCharsets.UTF_8)).isEqualTo("+OK\r\n");
        assertThat(new String(encoder.encode(Response.error("ERR bad")), StandardCharsets.UTF_8)).isEqualTo("-ERR bad\r\n");
        assertThat(new String(encoder.encode(Response.integer(123)), StandardCharsets.UTF_8)).isEqualTo(":123\r\n");
        assertThat(new String(encoder.encode(Response.bulkString("Krishna")), StandardCharsets.UTF_8))
                .isEqualTo("$7\r\nKrishna\r\n");
        assertThat(new String(encoder.encode(Response.nullBulkString()), StandardCharsets.UTF_8)).isEqualTo("$-1\r\n");
        assertThat(new String(encoder.encode(Response.nullArray()), StandardCharsets.UTF_8)).isEqualTo("*-1\r\n");
    }

    @Test
    void shouldHandleFragmentedReadsAndPipelinedCommands() throws IOException {
        byte[] cmd1 = "*3\r\n$3\r\nSET\r\n$4\r\nname\r\n$7\r\nKrishna\r\n".getBytes(StandardCharsets.UTF_8);
        byte[] cmd2 = "*2\r\n$3\r\nGET\r\n$4\r\nname\r\n".getBytes(StandardCharsets.UTF_8);
        byte[] combined = new byte[cmd1.length + cmd2.length];
        System.arraycopy(cmd1, 0, combined, 0, cmd1.length);
        System.arraycopy(cmd2, 0, combined, cmd1.length, cmd2.length);

        InputStream oneByteAtATime = new InputStream() {
            int pos = 0;

            @Override
            public int read() {
                return pos < combined.length ? (combined[pos++] & 0xFF) : -1;
            }
        };

        Request r1 = CommandParser.parse(decoder.decode(oneByteAtATime));
        Request r2 = CommandParser.parse(decoder.decode(oneByteAtATime));
        RespValue eof = decoder.decode(oneByteAtATime);

        assertThat(r1.getCommandName()).isEqualTo("SET");
        assertThat(r1.getArgsAsStrings()).containsExactly("name", "Krishna");
        assertThat(r2.getCommandName()).isEqualTo("GET");
        assertThat(r2.getArgsAsStrings()).containsExactly("name");
        assertThat(eof).isNull();
    }

    @Test
    void shouldParseInlineFallbackCommands() throws IOException {
        RespValue val = decoder.decode(new ByteArrayInputStream("set city Indore\r\n".getBytes(StandardCharsets.UTF_8)));
        Request req = CommandParser.parse(val);
        assertThat(req.getCommandName()).isEqualTo("SET");
        assertThat(req.getArgsAsStrings()).containsExactly("city", "Indore");
    }

    @Test
    void shouldRejectMalformedFramesAndEnforceLimits() {
        ProtocolDecoder strict = new ProtocolDecoder(10, 4, 32, 2);

        assertThatThrownBy(() -> strict.decode(stream("$11\r\n01234567890\r\n")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("exceeds limit");

        assertThatThrownBy(() -> strict.decode(stream("*5\r\n")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("exceeds limit");

        assertThatThrownBy(() -> strict.decode(stream("*1\r\n*1\r\n*1\r\n+hi\r\n")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("nesting depth");

        assertThatThrownBy(() -> strict.decode(stream("$3\r\nabcXX")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("CRLF");

        assertThatThrownBy(() -> strict.decode(stream("$-5\r\n")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("Invalid bulk string length");

        assertThatThrownBy(() -> strict.decode(stream("*-2\r\n")))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("Invalid array length");

        assertThatThrownBy(() -> CommandParser.parse(new RespValue.Array(List.of(new RespValue.Integer(1)))))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("bulk strings");
    }

    private static ByteArrayInputStream stream(String data) {
        return new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8));
    }
}

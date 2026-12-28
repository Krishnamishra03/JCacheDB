package io.jcachedb.cli;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CliConfigTest {

    @Test
    void shouldParseDefaultsAndOverrides() {
        CliConfig defaults = CliConfig.parse(new String[]{});
        assertThat(defaults.host()).isEqualTo("127.0.0.1");
        assertThat(defaults.port()).isEqualTo(7379);
        assertThat(defaults.scriptCommand()).isNull();
        assertThat(defaults.colorEnabled()).isTrue();
        assertThat(defaults.showHelp()).isFalse();

        CliConfig custom = CliConfig.parse(new String[]{"-h", "localhost", "-p", "7380", "-e", "PING", "--no-color"});
        assertThat(custom.host()).isEqualTo("localhost");
        assertThat(custom.port()).isEqualTo(7380);
        assertThat(custom.scriptCommand()).isEqualTo("PING");
        assertThat(custom.colorEnabled()).isFalse();
    }

    @Test
    void shouldRejectInvalidOptions() {
        assertThatThrownBy(() -> CliConfig.parse(new String[]{"-p", "99999"}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CliConfig.parse(new String[]{"--unknown"}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CliConfig.parse(new String[]{"-h"}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldNeverStoreAuthPasswordsInHistory() {
        CommandHistory history = new CommandHistory(2);
        history.record("SET a 1");
        history.record("AUTH super-secret-password");
        history.record("auth admin secret");
        history.record("GET a");
        history.record("DBSIZE");

        assertThat(history.getEntries()).containsExactly("GET a", "DBSIZE");
    }
}

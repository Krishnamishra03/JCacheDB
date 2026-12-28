package io.jcachedb.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Locale;

/**
 * Interactive command-line interface for JCacheDB.
 *
 * <p>Example: {@code jcachedb-cli -h 127.0.0.1 -p 7379}
 */
public final class JCacheDbCli {

    private static final String RESET = "\u001B[0m";
    private static final String GREEN = "\u001B[32m";
    private static final String RED = "\u001B[31m";
    private static final String CYAN = "\u001B[36m";
    private static final String YELLOW = "\u001B[33m";
    private static final String DIM = "\u001B[2m";

    private JCacheDbCli() {
    }

    /**
     * Launches the CLI in script mode ({@code -e}) or interactive REPL mode.
     *
     * @param args CLI arguments
     */
    public static void main(String[] args) {
        CliConfig config;
        try {
            config = CliConfig.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            printUsage();
            System.exit(1);
            return;
        }

        if (config.showHelp()) {
            printUsage();
            return;
        }

        try (CliClient client = new CliClient(config.host(), config.port())) {
            client.connect();
            if (config.scriptCommand() != null) {
                CliClient.TimedResponse res = client.send(config.scriptCommand());
                System.out.println(formatResponse(res.response(), config.colorEnabled()));
                return;
            }
            runInteractive(config, client);
        } catch (IOException e) {
            System.err.println(colorize("Connection error: " + e.getMessage(), RED, config.colorEnabled()));
            System.exit(1);
        }
    }

    private static void runInteractive(CliConfig config, CliClient client) throws IOException {
        CommandHistory history = new CommandHistory(500);
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in));
        String prompt = colorize(config.host() + ":" + config.port() + "> ", CYAN, config.colorEnabled());

        System.out.println(colorize("Connected to JCacheDB at " + config.host() + ":" + config.port()
                + " (type HELP for commands, QUIT to exit)", GREEN, config.colorEnabled()));

        while (true) {
            System.out.print(prompt);
            System.out.flush();
            String line = stdin.readLine();
            if (line == null) {
                break;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String upper = trimmed.toUpperCase(Locale.ROOT);
            if ("HELP".equals(upper)) {
                printCommandsHelp();
                continue;
            }
            if ("HISTORY".equals(upper)) {
                List<String> items = history.getEntries();
                for (int i = 0; i < items.size(); i++) {
                    System.out.println((i + 1) + "  " + items.get(i));
                }
                continue;
            }
            if ("EXIT".equals(upper)) {
                break;
            }

            history.record(trimmed);
            try {
                CliClient.TimedResponse reply = client.send(trimmed);
                System.out.println(formatResponse(reply.response(), config.colorEnabled()));
                System.out.println(colorize(String.format("(%.2f ms)", reply.elapsedMs()), DIM, config.colorEnabled()));
                if ("QUIT".equals(upper)) {
                    break;
                }
            } catch (IOException e) {
                System.out.println(colorize("Disconnected: " + e.getMessage(), RED, config.colorEnabled()));
                break;
            }
        }
    }

    private static String formatResponse(String response, boolean color) {
        if (response.startsWith("-")) {
            return colorize(response, RED, color);
        }
        if ("NIL".equals(response)) {
            return colorize("(nil)", YELLOW, color);
        }
        if ("OK".equals(response) || "PONG".equals(response)) {
            return colorize(response, GREEN, color);
        }
        return response;
    }

    private static String colorize(String text, String ansi, boolean enabled) {
        return enabled ? ansi + text + RESET : text;
    }

    private static void printUsage() {
        System.out.println("""
                Usage: jcachedb-cli [options]
                  -h, --host <host>     Server host (default: 127.0.0.1)
                  -p, --port <port>     Server port (default: 7379)
                  -e, --exec <cmd>      Execute a single command and exit
                      --no-color        Disable ANSI colored output
                      --help            Show this help text
                """);
    }

    private static void printCommandsHelp() {
        System.out.println("""
                Built-in CLI commands:
                  HELP                  Show command summary
                  HISTORY               Show session command history (AUTH omitted)
                  EXIT / QUIT           Close connection and exit

                Supported JCacheDB commands (Phase 3):
                  Connection : PING [msg], ECHO msg, QUIT
                  Strings    : SET, GET, SETNX, GETSET, APPEND, STRLEN, INCR, INCRBY, DECR, DECRBY, MGET, MSET
                  Keys       : DEL, EXISTS, TYPE, RENAME, DBSIZE
                  Server     : TIME, FLUSHDB, INFO
                """);
    }
}

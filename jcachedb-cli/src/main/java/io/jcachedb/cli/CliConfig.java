package io.jcachedb.cli;

/**
 * Parsed command-line options for {@link JCacheDbCli}.
 *
 * @param host          target server host
 * @param port          target server port
 * @param scriptCommand optional single command for non-interactive script mode
 * @param colorEnabled  whether ANSI colors should be emitted
 * @param showHelp      whether {@code --help} was requested
 */
public record CliConfig(
        String host,
        int port,
        String scriptCommand,
        boolean colorEnabled,
        boolean showHelp
) {
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 7379;

    /**
     * Parses CLI arguments such as {@code -h localhost -p 7379 -e "PING"}.
     *
     * @param args raw command-line arguments
     * @return parsed {@link CliConfig}
     */
    public static CliConfig parse(String[] args) {
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;
        String scriptCommand = null;
        boolean color = true;
        boolean help = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "-h", "--host" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + arg);
                    }
                    host = args[++i];
                }
                case "-p", "--port" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + arg);
                    }
                    port = Integer.parseInt(args[++i]);
                    if (port <= 0 || port > 65_535) {
                        throw new IllegalArgumentException("Port must be between 1 and 65535");
                    }
                }
                case "-e", "--exec" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + arg);
                    }
                    scriptCommand = args[++i];
                }
                case "--no-color" -> color = false;
                case "--help" -> help = true;
                default -> throw new IllegalArgumentException("Unknown option: " + arg);
            }
        }
        return new CliConfig(host, port, scriptCommand, color, help);
    }
}

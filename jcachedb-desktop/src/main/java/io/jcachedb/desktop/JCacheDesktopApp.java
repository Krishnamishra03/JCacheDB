package io.jcachedb.desktop;

import io.jcachedb.core.storage.InMemoryStorageEngine;
import io.jcachedb.server.ServerConfig;
import io.jcachedb.server.TCPServer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;

/**
 * Zero-dependency native desktop controller for JCacheDB Local Community Edition.
 *
 * <p>Provides Start / Stop / Restart server controls, live status indicator,
 * Open Dashboard action, and System Tray integration using JDK 21 Swing/AWT.
 */
public final class JCacheDesktopApp {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 7379;
    private static final String DASHBOARD_URL = "http://localhost:3000";

    private static final Color BG = new Color(0x09, 0x0D, 0x14);
    private static final Color SURFACE = new Color(0x15, 0x1D, 0x2A);
    private static final Color TEXT = new Color(0xF8, 0xFA, 0xFC);
    private static final Color GREEN = new Color(0x22, 0xC5, 0x5E);
    private static final Color RED = new Color(0xEF, 0x44, 0x44);

    private TCPServer server;
    private InMemoryStorageEngine engine;
    private JLabel statusLabel;
    private JButton startBtn;
    private JButton stopBtn;
    private JButton restartBtn;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new JCacheDesktopApp().createAndShowGui());
    }

    private void createAndShowGui() {
        JFrame frame = new JFrame("JCacheDB Control Center v1.0.0");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(460, 260);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        JLabel title = new JLabel("JCacheDB Local Community Edition", SwingConstants.CENTER);
        title.setForeground(TEXT);
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        root.add(title, BorderLayout.NORTH);

        statusLabel = new JLabel("● STOPPED (" + HOST + ":" + PORT + ")", SwingConstants.CENTER);
        statusLabel.setForeground(RED);
        statusLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        statusLabel.setOpaque(true);
        statusLabel.setBackground(SURFACE);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(16, 12, 16, 12));
        root.add(statusLabel, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(2, 2, 10, 10));
        buttons.setBackground(BG);

        startBtn = new JButton("Start Server");
        stopBtn = new JButton("Stop Server");
        restartBtn = new JButton("Restart Server");
        JButton dashboardBtn = new JButton("Open Dashboard");

        startBtn.addActionListener(e -> startServer(frame));
        stopBtn.addActionListener(e -> stopServer());
        restartBtn.addActionListener(e -> {
            stopServer();
            startServer(frame);
        });
        dashboardBtn.addActionListener(e -> openDashboard(frame));

        buttons.add(startBtn);
        buttons.add(stopBtn);
        buttons.add(restartBtn);
        buttons.add(dashboardBtn);
        root.add(buttons, BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                stopServer();
            }
        });

        setupTray(frame);
        updateControls();
        frame.setVisible(true);
    }

    private void startServer(JFrame parent) {
        if (server != null && server.isRunning()) {
            return;
        }
        try {
            engine = new InMemoryStorageEngine();
            ServerConfig config = new ServerConfig(HOST, PORT, 1_000, 300_000, 64 * 1024);
            server = new TCPServer(config, engine);
            server.start();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    parent,
                    "Failed to start JCacheDB on " + HOST + ":" + PORT + "\n" + ex.getMessage(),
                    "Port / Startup Error",
                    JOptionPane.ERROR_MESSAGE
            );
        }
        updateControls();
    }

    private void stopServer() {
        if (server != null) {
            server.stop();
            server = null;
        }
        updateControls();
    }

    private void openDashboard(JFrame parent) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(DASHBOARD_URL));
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(parent, "Open manually: " + DASHBOARD_URL);
        }
    }

    private void updateControls() {
        boolean running = server != null && server.isRunning();
        statusLabel.setText((running ? "● RUNNING" : "● STOPPED") + " (" + HOST + ":" + PORT + ")");
        statusLabel.setForeground(running ? GREEN : RED);
        startBtn.setEnabled(!running);
        stopBtn.setEnabled(running);
        restartBtn.setEnabled(running);
    }

    private void setupTray(JFrame frame) {
        if (!SystemTray.isSupported()) {
            return;
        }
        try {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            var g = img.createGraphics();
            g.setColor(new Color(0x63, 0x66, 0xF1));
            g.fillOval(1, 1, 14, 14);
            g.dispose();

            PopupMenu menu = new PopupMenu();
            MenuItem show = new MenuItem("Show JCacheDB");
            show.addActionListener(e -> {
                frame.setVisible(true);
                frame.toFront();
            });
            MenuItem exit = new MenuItem("Exit");
            exit.addActionListener(e -> {
                stopServer();
                System.exit(0);
            });
            menu.add(show);
            menu.add(exit);

            TrayIcon icon = new TrayIcon(img, "JCacheDB", menu);
            icon.setImageAutoSize(true);
            SystemTray.getSystemTray().add(icon);
        } catch (Exception ignored) {
            // Tray support is optional depending on desktop environment.
        }
    }
}

package dev.corelix.installer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.nio.file.Path;

/** Окно установщика: папка игры и кнопка «Установить». */
final class InstallerWindow {
    private InstallerWindow() {}

    static void show(Path defaultDir) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Corelix: установщик");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            JTextField dir = new JTextField(defaultDir.toString(), 36);
            JButton go = new JButton("Установить");
            JTextArea out = new JTextArea(10, 54);
            out.setEditable(false);
            JPanel top = new JPanel();
            top.add(new JLabel("Папка .minecraft:"));
            top.add(dir);
            top.add(go);
            top.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            f.add(top, BorderLayout.NORTH);
            f.add(new JScrollPane(out), BorderLayout.CENTER);
            go.addActionListener(e -> {
                go.setEnabled(false);
                out.setText("");
                Thread t = new Thread(() -> {
                    try {
                        Installer.install(Path.of(dir.getText().trim()), true,
                                s -> SwingUtilities.invokeLater(() -> out.append(s + "\n")));
                    } catch (Exception ex) {
                        SwingUtilities.invokeLater(() -> out.append("Ошибка: " + ex.getMessage() + "\n"));
                    }
                    SwingUtilities.invokeLater(() -> go.setEnabled(true));
                }, "corelix-install");
                t.setDaemon(true);
                t.start();
            });
            f.pack();
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }
}

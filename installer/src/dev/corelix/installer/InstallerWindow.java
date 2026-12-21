package dev.corelix.installer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.List;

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
            JPanel top = new JPanel(new GridLayout(0, 1, 0, 4));
            JPanel row1 = new JPanel();
            row1.add(new JLabel("Папка .minecraft:"));
            row1.add(dir);
            JComboBox<Releases.Entry> versions = new JComboBox<>();
            versions.setPrototypeDisplayValue(new Releases.Entry("v00.00.00", "00.00.00", null));
            JLabel status = new JLabel("Загружаю список версий...");
            JCheckBox fabricore = new JCheckBox("FabriCore (Fabric-моды)", false);
            JPanel row2 = new JPanel();
            row2.add(new JLabel("Версия:"));
            row2.add(versions);
            row2.add(fabricore);
            row2.add(go);
            row2.add(status);
            top.add(row1);
            top.add(row2);
            top.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            try {
                for (Releases.Entry en : Installer.embedded()) {
                    versions.addItem(en);
                }
                fabricore.setEnabled(Installer.hasFabricore());
            } catch (Exception ex) {
                go.setEnabled(false);
                status.setText("в установщике нет встроенной версии");
            }
            Thread loader = new Thread(() -> {
                String msg;
                List<Releases.Entry> all = null;
                try {
                    all = Releases.fetch();
                    msg = "Доступно версий: " + all.size();
                } catch (Exception ex) {
                    msg = "Нет сети, доступна только встроенная версия";
                }
                final List<Releases.Entry> list = all;
                final String text = msg;
                SwingUtilities.invokeLater(() -> {
                    if (list != null) {
                        List<Releases.Entry> embs = new java.util.ArrayList<>();
                        for (int i = 0; i < versions.getItemCount(); i++) {
                            embs.add(versions.getItemAt(i));
                        }
                        versions.removeAllItems();
                        for (Releases.Entry e : list) {
                            versions.addItem(e);
                        }
                        // встроенные версии остаются доступными и без релиза в списке
                        int pos = 0;
                        for (Releases.Entry emb : embs) {
                            boolean found = list.stream().anyMatch(e -> e.tag.equals(emb.tag) && e.mc.equals(emb.mc));
                            if (!found) {
                                versions.insertItemAt(emb, pos++);
                            }
                        }
                        versions.setSelectedIndex(0);
                        go.setEnabled(true);
                    }
                    status.setText(text);
                });
            }, "corelix-releases");
            loader.setDaemon(true);
            loader.start();
            f.add(top, BorderLayout.NORTH);
            f.add(new JScrollPane(out), BorderLayout.CENTER);
            go.addActionListener(e -> {
                go.setEnabled(false);
                out.setText("");
                Thread t = new Thread(() -> {
                    try {
                        java.util.function.Consumer<String> log = s -> SwingUtilities.invokeLater(() -> out.append(s + "\n"));
                        Releases.Entry sel = (Releases.Entry) versions.getSelectedItem();
                        Path target = Path.of(dir.getText().trim());
                        if (sel == null || sel.embedded()) {
                            Installer.install(target, sel.mc, fabricore.isSelected(), true, log);
                        } else {
                            Releases.installOnline(sel, target, fabricore.isSelected(), log);
                        }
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

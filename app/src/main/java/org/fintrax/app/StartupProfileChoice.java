package org.fintrax.app;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.AbstractAction;
import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** First-run choice shown before Spring or either profile is initialized. */
final class StartupProfileChoice {
    private StartupProfileChoice() {
    }

    static Selection show() {
        boolean german = "de".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
        String title = german ? "Fintrax einrichten" : "Set up Fintrax";
        String heading = german ? "Wie möchten Sie Fintrax verwenden?" : "How would you like to use Fintrax?";
        String explanation = german
                ? "Das Demo nutzt Beispieldaten und lässt persönliche Daten unangetastet."
                : "Demo uses fictional sample data and leaves personal data untouched.";
        String personalLabel = german ? "Persönliches Profil einrichten" : "Set up personal profile";
        String demoLabel = german ? "Demo ausprobieren" : "Try demo";
        JDialog dialog = new JDialog((java.awt.Frame) null, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        Selection[] selection = {Selection.CANCEL};
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.setPreferredSize(new Dimension(388, 160));
        JLabel message = new JLabel("<html><b>" + heading + "</b><br><br>" + explanation + "</html>");
        content.add(message, BorderLayout.CENTER);

        JButton personal = new JButton(personalLabel);
        ensureMinimumButtonHeight(personal);
        personal.setFont(personal.getFont().deriveFont(Font.BOLD));
        personal.setBackground(UIManager.getColor("Button.default.background"));
        personal.addActionListener(event -> {
            selection[0] = Selection.PERSONAL;
            dialog.dispose();
        });
        JButton demo = new JButton(demoLabel);
        ensureMinimumButtonHeight(demo);
        demo.addActionListener(event -> {
            selection[0] = Selection.DEMO;
            dialog.dispose();
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(demo);
        actions.add(personal);
        content.add(actions, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(personal);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "cancel-choice");
        dialog.getRootPane().getActionMap().put("cancel-choice", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                selection[0] = Selection.CANCEL;
                dialog.dispose();
            }
        });
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                dialog.dispose();
            }
        });
        dialog.setMinimumSize(new Dimension(350, 150));
        dialog.setMaximumSize(new Dimension(420, 250));
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        return selection[0];
    }

    private static void ensureMinimumButtonHeight(JButton button) {
        Dimension preferredSize = button.getPreferredSize();
        button.setMinimumSize(new Dimension(0, 36));
        button.setPreferredSize(new Dimension(preferredSize.width, Math.max(36, preferredSize.height)));
    }

    enum Selection {
        PERSONAL,
        DEMO,
        CANCEL
    }
}

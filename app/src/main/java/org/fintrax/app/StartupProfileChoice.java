package org.fintrax.app;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.GridLayout;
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
        String cancelLabel = german ? "Abbrechen" : "Cancel";

        JDialog dialog = new JDialog((java.awt.Frame) null, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        Selection[] selection = {Selection.CANCEL};
        JPanel content = new JPanel(new BorderLayout(12, 16));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 24, 16, 24));
        JLabel message = new JLabel("<html><b>" + heading + "</b><br><br>" + explanation + "</html>");
        content.add(message, BorderLayout.CENTER);

        JButton personal = new JButton(personalLabel);
        personal.setFont(personal.getFont().deriveFont(Font.BOLD));
        personal.setBackground(UIManager.getColor("Button.default.background"));
        personal.addActionListener(event -> {
            selection[0] = Selection.PERSONAL;
            dialog.dispose();
        });
        JButton demo = new JButton(demoLabel);
        demo.addActionListener(event -> {
            selection[0] = Selection.DEMO;
            dialog.dispose();
        });
        JButton cancel = new JButton(cancelLabel);
        cancel.addActionListener(event -> dialog.dispose());
        JPanel actions = new JPanel(new GridLayout(1, 3, 8, 0));
        actions.add(personal);
        actions.add(demo);
        actions.add(cancel);
        content.add(actions, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(personal);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                dialog.dispose();
            }
        });
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        return selection[0];
    }

    enum Selection {
        PERSONAL,
        DEMO,
        CANCEL
    }
}

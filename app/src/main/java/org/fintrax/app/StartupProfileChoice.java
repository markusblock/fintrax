package org.fintrax.app;

import org.fintrax.config.I18n;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;

/** First-run choice shown before Spring or either profile is initialized. */
final class StartupProfileChoice {
    private StartupProfileChoice() {
    }

    static Selection show() {
        JDialog dialog = new JDialog((java.awt.Frame) null, I18n.get("startup.profileChoice.title"),
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        Selection[] selection = {Selection.CANCEL};
        DialogContent content = createContent(choice -> {
            selection[0] = choice;
            dialog.dispose();
        });
        dialog.setContentPane(content.panel());
        dialog.getRootPane().setDefaultButton(content.okButton());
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
        dialog.setMaximumSize(new Dimension(420, 390));
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        return selection[0];
    }

    static DialogContent createContent(Consumer<Selection> onSelection) {
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.setPreferredSize(new Dimension(388, 330));

        JRadioButton demo = new JRadioButton(I18n.get("startup.profileChoice.demo"));
        JRadioButton personal = new JRadioButton(I18n.get("startup.profileChoice.personal"), true);
        ButtonGroup profileOptions = new ButtonGroup();
        profileOptions.add(demo);
        profileOptions.add(personal);

        JLabel welcome = new JLabel(I18n.get("startup.profileChoice.welcome"));
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD, 18f));
        JLabel subtitle = new JLabel(I18n.get("startup.profileChoice.subtitle"));
        JPanel introCopy = new JPanel();
        introCopy.setOpaque(false);
        introCopy.setLayout(new BoxLayout(introCopy, BoxLayout.Y_AXIS));
        introCopy.add(welcome);
        introCopy.add(javax.swing.Box.createVerticalStrut(4));
        introCopy.add(subtitle);
        JLabel icon = new JLabel(new ImageIcon(
                StartupProfileChoice.class.getResource("/icons/fintrax-48.png")));
        JPanel intro = new JPanel(new BorderLayout(12, 0));
        intro.setOpaque(false);
        intro.add(icon, BorderLayout.WEST);
        intro.add(introCopy, BorderLayout.CENTER);

        JPanel demoCard = createOptionCard(demo, I18n.get("startup.profileChoice.demo.description"));
        JPanel personalCard = createOptionCard(personal,
                I18n.get("startup.profileChoice.personal.description"));
        Runnable refreshCardStyles = () -> {
            styleOptionCard(demoCard, demo.isSelected());
            styleOptionCard(personalCard, personal.isSelected());
        };
        demo.addActionListener(event -> refreshCardStyles.run());
        personal.addActionListener(event -> refreshCardStyles.run());
        addCardSelection(demoCard, demo, refreshCardStyles);
        addCardSelection(personalCard, personal, refreshCardStyles);
        refreshCardStyles.run();
        JPanel options = new JPanel();
        options.setOpaque(false);
        options.setLayout(new BoxLayout(options, BoxLayout.Y_AXIS));
        options.add(demoCard);
        options.add(javax.swing.Box.createVerticalStrut(8));
        options.add(personalCard);

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.add(intro, BorderLayout.NORTH);
        body.add(options, BorderLayout.CENTER);
        content.add(body, BorderLayout.CENTER);

        JButton close = new JButton(I18n.get("startup.profileChoice.close"));
        ensureMinimumButtonHeight(close);
        close.addActionListener(event -> onSelection.accept(Selection.CANCEL));
        JButton ok = new JButton(I18n.get("startup.profileChoice.ok"));
        ensureMinimumButtonHeight(ok);
        ok.setFont(ok.getFont().deriveFont(Font.BOLD));
        ok.setBackground(UIManager.getColor("Button.default.background"));
        ok.addActionListener(event -> onSelection.accept(
                demo.isSelected() ? Selection.DEMO : Selection.PERSONAL));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(close);
        actions.add(ok);
        content.add(actions, BorderLayout.SOUTH);
        return new DialogContent(content, ok);
    }

    private static JPanel createOptionCard(JRadioButton option, String description) {
        option.setOpaque(false);
        option.getAccessibleContext().setAccessibleDescription(description);
        JTextArea supportingText = new JTextArea(description);
        supportingText.setEditable(false);
        supportingText.setFocusable(false);
        supportingText.setLineWrap(true);
        supportingText.setWrapStyleWord(true);
        supportingText.setRows(3);
        supportingText.setColumns(40);
        supportingText.setFont(UIManager.getFont("Label.font").deriveFont(Font.PLAIN, 12f));
        supportingText.setOpaque(false);

        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.add(option, BorderLayout.NORTH);
        card.add(supportingText, BorderLayout.CENTER);
        return card;
    }

    private static void addCardSelection(JPanel card, JRadioButton option, Runnable refreshCardStyles) {
        MouseAdapter selectOption = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                option.setSelected(true);
                refreshCardStyles.run();
            }
        };
        addMouseListenerRecursively(card, option, selectOption);
    }

    private static void addMouseListenerRecursively(Component component, JRadioButton option,
                                                    MouseAdapter listener) {
        if (component != option) {
            component.addMouseListener(listener);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                addMouseListenerRecursively(child, option, listener);
            }
        }
    }

    private static void styleOptionCard(JPanel card, boolean selected) {
        Color borderColor = UIManager.getColor(selected ? "Component.focusColor" : "Separator.foreground");
        if (borderColor == null) {
            borderColor = UIManager.getColor(selected ? "Button.default.background" : "controlShadow");
        }
        if (borderColor == null) {
            borderColor = UIManager.getColor("Panel.foreground");
        }
        int borderWidth = selected ? 2 : 1;
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(borderColor, borderWidth),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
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

    record DialogContent(JPanel panel, JButton okButton) {
    }
}

package org.fintrax.app;

import org.fintrax.config.I18n;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupProfileChoiceTest {
    private Locale previousLocale;

    @BeforeEach
    void useGermanLabels() {
        previousLocale = I18n.getCurrentLocale();
        I18n.setLocale(Locale.GERMAN);
    }

    @AfterEach
    void restoreLocale() {
        I18n.setLocale(previousLocale);
    }

    @Test
    void firstStartDialogShowsBothOptionsAndOkCloseActions() {
        JPanel content = createContent(choice -> {});
        content.setSize(content.getPreferredSize());
        layoutRecursively(content);

        List<JRadioButton> options = findRadioButtons(content);
        List<JButton> buttons = findButtons(content);

        assertEquals(List.of("Fintrax im Demomodus ausprobieren", "Persönliches Profil erstellen"),
                options.stream().map(JRadioButton::getText).toList());
        assertEquals(List.of("Schließen", "OK"), buttons.stream().map(JButton::getText).toList());
        assertTrue(options.get(1).isSelected(), "Personal profile should be selected by default");
        for (Component component : allControls(options, buttons)) {
            assertWithinDialog(content, component);
        }
        for (JTextArea explanation : findTextAreas(content)) {
            assertWithinDialog(content, explanation);
            assertTrue(explanation.getHeight() >= explanation.getPreferredSize().height,
                    "Choice explanation must be fully visible: " + explanation.getText());
        }
    }

    @Test
    void firstStartDialogTitleIsLocalized() {
        assertEquals("Erster Start von Fintrax", I18n.get("startup.profileChoice.title"));

        I18n.setLocale(Locale.ENGLISH);

        assertEquals("First start of Fintrax", I18n.get("startup.profileChoice.title"));
    }

    @Test
    void firstStartDialogShowsBrandIconAndChoiceExplanations() {
        JPanel content = createContent(choice -> {});
        List<JLabel> labels = findLabels(content);

        assertTrue(labels.stream().anyMatch(label -> label.getIcon() != null), "Fintrax icon should be shown");
        assertTrue(findTextAreas(content).stream().anyMatch(text -> text.getText().equals(
                        I18n.get("startup.profileChoice.demo.description"))),
                "Demo option should explain sample data and isolation");
        assertTrue(findTextAreas(content).stream().anyMatch(text -> text.getText().equals(
                        I18n.get("startup.profileChoice.personal.description"))),
                "Personal option should explain what profile is for");
    }

    @Test
    void okConfirmsSelectedProfile() {
        List<StartupProfileChoice.Selection> selections = new ArrayList<>();
        JPanel content = createContent(selections::add);
        JButton ok = findButton(content, "OK");
        JRadioButton demo = findRadioButton(content, "Fintrax im Demomodus ausprobieren");
        assertNotNull(ok);
        assertNotNull(demo);

        ok.doClick();
        demo.doClick();
        ok.doClick();

        assertEquals(List.of(StartupProfileChoice.Selection.PERSONAL, StartupProfileChoice.Selection.DEMO),
                selections);
    }

    @Test
    void clickingOptionCardSelectsItsRadioButton() {
        JPanel content = createContent(choice -> {});
        JRadioButton demo = findRadioButton(content, "Fintrax im Demomodus ausprobieren");
        assertNotNull(demo);

        JPanel card = (JPanel) demo.getParent();
        JPanel personalCard = (JPanel) findRadioButton(content, "Persönliches Profil erstellen").getParent();
        Insets initiallySelected = personalCard.getBorder().getBorderInsets(personalCard);
        Insets initiallyUnselected = card.getBorder().getBorderInsets(card);
        assertTrue(initiallySelected.left > initiallyUnselected.left,
                "Selected profile card should have stronger accent border");

        card.dispatchEvent(new MouseEvent(card, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));

        assertTrue(demo.isSelected());
        assertTrue(card.getBorder().getBorderInsets(card).left
                        > personalCard.getBorder().getBorderInsets(personalCard).left,
                "Accent should follow selected profile card");
    }

    @Test
    void closeCancelsProfileChoice() {
        List<StartupProfileChoice.Selection> selections = new ArrayList<>();
        JPanel content = createContent(selections::add);
        JButton close = findButton(content, "Schließen");
        assertNotNull(close);

        close.doClick();

        assertEquals(List.of(StartupProfileChoice.Selection.CANCEL), selections);
    }

    private static JPanel createContent(Consumer<StartupProfileChoice.Selection> selection) {
        return StartupProfileChoice.createContent(selection).panel();
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();
        for (Component component : container.getComponents()) {
            if (component instanceof Container child) {
                layoutRecursively(child);
            }
        }
    }

    private static List<JButton> findButtons(Container container) {
        List<JButton> buttons = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (component instanceof JButton button) {
                buttons.add(button);
            } else if (component instanceof Container child) {
                buttons.addAll(findButtons(child));
            }
        }
        return buttons;
    }

    private static List<JRadioButton> findRadioButtons(Container container) {
        List<JRadioButton> buttons = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (component instanceof JRadioButton button) {
                buttons.add(button);
            } else if (component instanceof Container child) {
                buttons.addAll(findRadioButtons(child));
            }
        }
        return buttons;
    }

    private static List<JLabel> findLabels(Container container) {
        List<JLabel> labels = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel label) {
                labels.add(label);
            } else if (component instanceof Container child) {
                labels.addAll(findLabels(child));
            }
        }
        return labels;
    }

    private static List<JTextArea> findTextAreas(Container container) {
        List<JTextArea> textAreas = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (component instanceof JTextArea textArea) {
                textAreas.add(textArea);
            } else if (component instanceof Container child) {
                textAreas.addAll(findTextAreas(child));
            }
        }
        return textAreas;
    }

    private static JRadioButton findRadioButton(Container container, String text) {
        return findRadioButtons(container).stream()
                .filter(button -> button.getText().equals(text))
                .findFirst()
                .orElse(null);
    }

    private static JButton findButton(Container container, String text) {
        return findButtons(container).stream()
                .filter(button -> button.getText().equals(text))
                .findFirst()
                .orElse(null);
    }

    private static List<Component> allControls(List<JRadioButton> options, List<JButton> buttons) {
        List<Component> controls = new ArrayList<>(options);
        controls.addAll(buttons);
        return controls;
    }

    private static void assertWithinDialog(JPanel content, Component component) {
        Rectangle bounds = javax.swing.SwingUtilities.convertRectangle(
                component.getParent(), component.getBounds(), content);
        assertTrue(bounds.x >= 0 && bounds.y >= 0
                        && bounds.getMaxX() <= content.getWidth()
                        && bounds.getMaxY() <= content.getHeight(),
                () -> component + " is clipped by first-start dialog: " + bounds);
    }
}

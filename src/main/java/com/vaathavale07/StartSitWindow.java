package com.vaathavale07;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;

final class StartSitWindow {

    static void open(StartSit comparison, int initialWeek) {
        SwingUtilities.invokeLater(() -> show(comparison, initialWeek));
    }

    private static void show(StartSit comparison, int initialWeek) {
        JFrame frame = new JFrame("Fantasy Football Start/Sit");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(createContent(comparison, initialWeek));
        frame.pack();
        frame.setLocationByPlatform(true);
        frame.setVisible(true);
    }

    static JPanel createContent(StartSit comparison, int initialWeek) {
        JSpinner week = new JSpinner(new SpinnerNumberModel(initialWeek, 1, 18, 1));
        ReceiverPicker first = new ReceiverPicker("First receiver");
        ReceiverPicker second = new ReceiverPicker("Second receiver");
        JButton compare = new JButton("Compare players");
        JTextArea output = new JTextArea(12, 76);
        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        output.setLineWrap(true);
        output.setWrapStyleWord(true);

        Runnable loadPlayers = () -> {
            var players = comparison.playersBefore((int) week.getValue());
            first.setPlayers(players);
            second.setPlayers(players);
            output.setText("Choose two wide receivers to compare.");
        };
        loadPlayers.run();
        week.addChangeListener(event -> loadPlayers.run());
        compare.addActionListener(event -> {
            StartSit.Player one = first.selectedPlayer();
            StartSit.Player two = second.selectedPlayer();
            if (one == null || two == null) {
                output.setText("Choose two wide receivers to compare.");
                return;
            }

            try {
                output.setText(comparison.compare((int) week.getValue(), List.of(one, two)));
            } catch (IllegalArgumentException error) {
                output.setText(error.getMessage());
            }
            output.setCaretPosition(0);
        });

        JPanel controls = new JPanel(new BorderLayout(12, 0));
        JLabel weekLabel = new JLabel("Week");
        weekLabel.setLabelFor(week);
        controls.add(weekLabel, BorderLayout.WEST);
        controls.add(week, BorderLayout.CENTER);
        controls.add(compare, BorderLayout.EAST);

        JPanel pickers = new JPanel(new GridLayout(1, 2, 12, 0));
        pickers.add(first);
        pickers.add(second);

        JPanel input = new JPanel(new BorderLayout(0, 12));
        input.add(controls, BorderLayout.NORTH);
        input.add(pickers, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.add(input, BorderLayout.NORTH);
        content.add(new JScrollPane(output), BorderLayout.CENTER);
        return content;
    }

    private static final class ReceiverPicker extends JPanel {
        private final JTextField search = new JTextField();
        private final JList<StartSit.Player> results = new JList<>();
        private final JLabel status = new JLabel();
        private List<StartSit.Player> players = List.of();

        ReceiverPicker(String label) {
            super(new BorderLayout(0, 5));

            JLabel searchLabel = new JLabel(label);
            searchLabel.setLabelFor(search);
            search.getAccessibleContext().setAccessibleDescription("Type a name, then select a receiver below.");
            results.getAccessibleContext().setAccessibleName(label + " search results");
            results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            results.setVisibleRowCount(5);
            results.setPrototypeCellValue(new StartSit.Player("", "Example Receiver", "TEAM"));

            JPanel header = new JPanel(new BorderLayout(0, 3));
            header.add(searchLabel, BorderLayout.NORTH);
            header.add(search, BorderLayout.CENTER);
            add(header, BorderLayout.NORTH);
            add(new JScrollPane(results), BorderLayout.CENTER);
            add(status, BorderLayout.SOUTH);

            search.getDocument().addDocumentListener(new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent event) {
                    refresh();
                }

                @Override
                public void removeUpdate(DocumentEvent event) {
                    refresh();
                }

                @Override
                public void changedUpdate(DocumentEvent event) {
                    refresh();
                }
            });
            results.addListSelectionListener(event -> {
                if (!event.getValueIsAdjusting()) {
                    updateStatus();
                }
            });
        }

        void setPlayers(List<StartSit.Player> players) {
            this.players = players;
            refresh();
        }

        StartSit.Player selectedPlayer() {
            return results.getSelectedValue();
        }

        private void refresh() {
            var matches = PlayerSearch.matching(players, search.getText());
            results.setListData(matches.toArray(StartSit.Player[]::new));
            results.clearSelection();
            if (!matches.isEmpty()) {
                results.ensureIndexIsVisible(0);
            }
            updateStatus();
        }

        private void updateStatus() {
            StartSit.Player selected = selectedPlayer();
            int size = results.getModel().getSize();
            if (selected != null) {
                status.setText("Selected: " + selected);
            } else if (size == 0) {
                status.setText("No matching receivers");
            } else {
                status.setText(size + (size == 1 ? " match. Select the receiver." : " matches. Select a receiver."));
            }
        }
    }
}

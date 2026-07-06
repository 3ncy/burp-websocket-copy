import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import burp.api.montoya.proxy.ProxyWebSocketMessage;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;
import burp.api.montoya.ui.contextmenu.WebSocketContextMenuEvent;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.StringSelection;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.stream.Collectors;

public class Extension implements BurpExtension {

    private MontoyaApi api;
    private DefaultTableModel model;
    private JTable table;
    private List<ProxyWebSocketMessage> currentMessages;

    @Override
    public void initialize(MontoyaApi api) {
        this.api = api;
        api.extension().setName("WebSocket Details Copier");

        api.userInterface().registerContextMenuItemsProvider(new ContextMenuItemsProvider() {
            @Override
            public List<Component> provideMenuItems(WebSocketContextMenuEvent contextMenuEvent) {
                JMenuItem copyNotesItem = new JMenuItem("Copy Notes of Selected Rows");

                copyNotesItem.addActionListener(l -> {
                    // Copy the notes of the selected rows in the main Proxy table to the clipboard
                    String joined = contextMenuEvent.selectedWebSocketMessages()
                            .stream()
                            .map(msg -> msg.annotations().notes())
                            .filter(n -> n != null && !n.isEmpty())
                            .collect(Collectors.joining(System.lineSeparator()));
                    Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
                    clipboard.setContents(new StringSelection(joined), null);
                });

                return List.of(copyNotesItem);
            }
        });

        JPanel panel = buildPanel();
        api.userInterface().registerSuiteTab("WS Notes", panel);

        // Populate once at load; refresh via the button below whenever needed
        refreshTable();
    }

    private JPanel buildPanel() {
        model = new DefaultTableModel(new Object[] { "#", "Direction", "Length", "Note" }, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);

        // Bind Ctrl+Shift+C to "copy notes of selected rows" on this table
        KeyStroke copyStroke = KeyStroke.getKeyStroke(KeyEvent.VK_C,
                KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK);

        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(copyStroke, "copyNotes");
        table.getActionMap().put("copyNotes", new AbstractActionCopyNotes());

        JButton refreshBtn = new JButton("Refresh from Proxy history");
        refreshBtn.addActionListener(e -> refreshTable());

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        panel.add(refreshBtn, BorderLayout.SOUTH);
        return panel;
    }

    private void refreshTable() {
        currentMessages = api.proxy().webSocketHistory();
        model.setRowCount(0);
        for (int i = 0; i < currentMessages.size(); i++) {
            ProxyWebSocketMessage msg = currentMessages.get(i);
            String note = msg.annotations().notes();
            model.addRow(new Object[] {
                    i,
                    msg.direction(),
                    msg.payload().length(),
                    note == null ? "" : note
            });
        }
    }

    private class AbstractActionCopyNotes extends AbstractAction {
        @Override
        public void actionPerformed(java.awt.event.ActionEvent e) {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0)
                return;

            // Agregate the notes of the selected rows in the separate table, join by newlines
            String joined = java.util.Arrays.stream(selectedRows)
                    .mapToObj(row -> currentMessages.get(row).annotations().notes())
                    .filter(n -> n != null && !n.isEmpty())
                    .collect(Collectors.joining(System.lineSeparator()));

            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            clipboard.setContents(new StringSelection(joined), null);
        }
    }
}
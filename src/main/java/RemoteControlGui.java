import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class RemoteControlGui extends JFrame {

    private static class VehicleState {
        final String id;
        String model = "Unknown";
        String status = "disconnected";
        boolean onTrack = false;
        int battery = -1;
        int speed = 0;
        int startTrackId = -1;
        long lapStartMs = 0L;
        long bestLapMs = Long.MAX_VALUE;
        int laps = 0;

        VehicleState(String id) {
            this.id = id;
        }
    }

    private final String rcId;
    private final MqttAsyncClient client;
    private final Map<String, VehicleState> vehicles = new ConcurrentHashMap<>();

    private final DefaultComboBoxModel<String> vehicleComboModel = new DefaultComboBoxModel<>();
    private final JComboBox<String> vehicleCombo = new JComboBox<>(vehicleComboModel);
    private final DefaultTableModel tableModel = new DefaultTableModel(
        new String[]{"Vehicle ID", "Model", "Status", "On Track", "Battery", "Speed", "Laps", "Best Lap"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JSlider velocitySlider = new JSlider(0, 1000, 350);
    private final JLabel velocityLabel = new JLabel("Velocity: 350");
    private final JSlider accelSlider = new JSlider(0, 2000, 500);
    private final JLabel accelLabel = new JLabel("Accel: 500");
    private final JCheckBox applyAllCheck = new JCheckBox("Apply to ALL connected cars");
    private final JLabel streamStatusLabel = new JLabel("Stream: STOPPED");
    private final JTextArea logArea = new JTextArea(8, 50);

    private Timer speedStreamTimer;

    public RemoteControlGui(String rcId) throws Exception {
        super("Anki Overdrive Event-Driven Remote Control (" + rcId + ")");
        this.rcId = rcId;
        this.client = (MqttAsyncClient) MqttJson.connect("rc-gui-" + rcId);

        buildUi();
        setupMqtt();
    }

    private void buildUi() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        ((JComponent) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));

        // Top Bar: Host Discovery + Discovered Vehicle Selector
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        JButton discoverOnBtn = new JButton("Discover ON");
        JButton discoverOffBtn = new JButton("Discover OFF");
        JButton connectBtn = new JButton("Connect");
        JButton disconnectBtn = new JButton("Disconnect");

        vehicleCombo.setEditable(true);
        vehicleCombo.setPreferredSize(new Dimension(150, 26));

        discoverOnBtn.addActionListener(e -> emitHostEvent("discover", Map.of("value", true)));
        discoverOffBtn.addActionListener(e -> emitHostEvent("discover", Map.of("value", false)));
        connectBtn.addActionListener(e -> emitForTargets("connect", Map.of("value", true)));
        disconnectBtn.addActionListener(e -> {
            stopSpeedStream(false);
            emitForTargets("connect", Map.of("value", false));
        });

        topPanel.add(discoverOnBtn);
        topPanel.add(discoverOffBtn);
        topPanel.add(new JLabel("  Discovered Vehicle:"));
        topPanel.add(vehicleCombo);
        topPanel.add(connectBtn);
        topPanel.add(disconnectBtn);
        topPanel.add(applyAllCheck);
        add(topPanel, BorderLayout.NORTH);

        // Center: Live Multi-Vehicle Telemetry & Lap Table
        JTable table = new JTable(tableModel);
        table.setRowHeight(24);
        table.getSelectionModel().addListSelectionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                String id = (String) tableModel.getValueAt(row, 0);
                vehicleCombo.setSelectedItem(id);
            }
        });
        add(new JScrollPane(table), BorderLayout.CENTER);

        // Bottom: Speed, Lights, Lap Reset & Event Log
        JPanel bottomPanel = new JPanel(new BorderLayout(8, 8));
        JPanel controlsPanel = new JPanel(new GridLayout(2, 1, 6, 6));

        // Row 1: Continuous Speed & Acceleration Controls
        JPanel speedPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        velocitySlider.setPreferredSize(new Dimension(150, 36));
        velocitySlider.setMajorTickSpacing(250);
        velocitySlider.setPaintTicks(false);
        velocitySlider.addChangeListener(e -> {
            velocityLabel.setText("Velocity: " + velocitySlider.getValue());
            if (isStreaming()) {
                emitCurrentSpeed(false);
            }
        });

        accelSlider.setPreferredSize(new Dimension(140, 36));
        accelSlider.setMajorTickSpacing(500);
        accelSlider.setPaintTicks(false);
        accelSlider.addChangeListener(e -> {
            accelLabel.setText("Accel: " + accelSlider.getValue());
            if (isStreaming()) {
                emitCurrentSpeed(false);
            }
        });

        JButton startBtn = new JButton("START");
        JButton stopBtn = new JButton("STOP");
        JButton resetLapBtn = new JButton("Reset Lap Timer");

        startBtn.addActionListener(e -> startSpeedStream());
        stopBtn.addActionListener(e -> stopSpeedStream(true));
        resetLapBtn.addActionListener(e -> resetSelectedLap());

        speedPanel.add(startBtn);
        speedPanel.add(stopBtn);
        speedPanel.add(streamStatusLabel);
        speedPanel.add(velocityLabel);
        speedPanel.add(velocitySlider);
        speedPanel.add(accelLabel);
        speedPanel.add(accelSlider);
        speedPanel.add(resetLapBtn);

        // Row 2: Lights
        JPanel lightsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        JButton strobeBtn = new JButton("Tail Strobe ON");
        JButton brakeBtn = new JButton("Tail Steady ON");
        JButton headlightsBtn = new JButton("Headlights ON");
        JButton lightsOffBtn = new JButton("All Lights OFF");

        strobeBtn.addActionListener(e -> emitForTargets("lights", Map.of(
            "tail", Map.of("effect", "strobe", "start", 15, "end", 0, "frequency", 100)
        )));
        brakeBtn.addActionListener(e -> emitForTargets("lights", Map.of(
            "tail", Map.of("effect", "steady", "start", 15, "end", 15, "frequency", 0)
        )));
        headlightsBtn.addActionListener(e -> emitForTargets("lights", Map.of(
            "frontGreen", Map.of("effect", "steady", "start", 15, "end", 15, "frequency", 0),
            "frontRed", Map.of("effect", "steady", "start", 15, "end", 15, "frequency", 0)
        )));
        lightsOffBtn.addActionListener(e -> emitForTargets("lights", Map.of(
            "tail", Map.of("effect", "off", "start", 0, "end", 0, "frequency", 0),
            "frontGreen", Map.of("effect", "off", "start", 0, "end", 0, "frequency", 0),
            "frontRed", Map.of("effect", "off", "start", 0, "end", 0, "frequency", 0)
        )));

        lightsPanel.add(new JLabel("Lights:"));
        lightsPanel.add(strobeBtn);
        lightsPanel.add(brakeBtn);
        lightsPanel.add(headlightsBtn);
        lightsPanel.add(lightsOffBtn);

        controlsPanel.add(speedPanel);
        controlsPanel.add(lightsPanel);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        bottomPanel.add(controlsPanel, BorderLayout.NORTH);
        bottomPanel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);

        pack();
        setLocationRelativeTo(null);
    }

    private boolean isStreaming() {
        return speedStreamTimer != null && speedStreamTimer.isRunning();
    }

    private void startSpeedStream() {
        if (speedStreamTimer == null) {
            speedStreamTimer = new Timer(250, e -> emitCurrentSpeed(false));
        }
        emitCurrentSpeed(true);
        speedStreamTimer.start();
        streamStatusLabel.setText("Stream: RUNNING");
        log("Started continuous speed stream");
    }

    private void stopSpeedStream(boolean sendZeroVelocity) {
        if (speedStreamTimer != null) {
            speedStreamTimer.stop();
        }
        streamStatusLabel.setText("Stream: STOPPED");
        if (sendZeroVelocity) {
            int accel = Math.max(accelSlider.getValue(), 500);
            emitForTargets("speed", Map.of("velocity", 0, "acceleration", accel));
            log("Stopped speed stream and emitted velocity=0");
        }
    }

    private void emitCurrentSpeed(boolean verbose) {
        int vel = velocitySlider.getValue();
        int acc = accelSlider.getValue();
        emitForTargets("speed", Map.of("velocity", vel, "acceleration", acc), verbose);
    }

    private void setupMqtt() throws Exception {
        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                String raw = new String(message.getPayload(), StandardCharsets.UTF_8);
                if (raw.isBlank()) return;
                SwingUtilities.invokeLater(() -> handleIncomingMessage(topic, raw));
            }

            @Override public void disconnected(MqttDisconnectResponse r) {
                SwingUtilities.invokeLater(() -> {
                    stopSpeedStream(false);
                    log("Disconnected from broker");
                });
            }
            @Override public void mqttErrorOccurred(MqttException ex) { log("MQTT error: " + ex.getMessage()); }
            @Override public void deliveryComplete(IMqttToken token) {}
            @Override public void connectComplete(boolean reconnect, String uri) { log("Connected to " + uri); }
            @Override public void authPacketArrived(int reasonCode, MqttProperties properties) {}
        });

        client.subscribe("Anki/Hosts/U/+/E/vehicle/discovered/+", 1).waitForCompletion();
        client.subscribe("Anki/Vehicles/U/+/S/#", 1).waitForCompletion();
        client.subscribe("Anki/Vehicles/U/+/E/#", 1).waitForCompletion();
    }

    private void handleIncomingMessage(String topic, String raw) {
        try {
            JsonNode root = MqttJson.MAPPER.readTree(raw);
            JsonNode val = root.path("value");
            String[] parts = topic.split("/");

            if (parts.length >= 8 && "discovered".equals(parts[6])) {
                String vid = parts[7];
                VehicleState vs = registerVehicle(vid);
                if (val.has("model")) vs.model = val.path("model").asText(vs.model);
                refreshTable();
                return;
            }

            if (parts.length >= 5 && "Vehicles".equals(parts[1])) {
                String vid = parts[3];
                String kind = parts[4];
                VehicleState vs = registerVehicle(vid);

                if ("S".equals(kind)) {
                    if (topic.endsWith("/S/status")) {
                        vs.status = val.asText(vs.status);
                    } else if (topic.endsWith("/S/onTrack")) {
                        vs.onTrack = val.asBoolean(false);
                    } else if (topic.endsWith("/S/battery/level")) {
                        vs.battery = val.asInt(-1);
                    }
                } else if ("E".equals(kind)) {
                    if (topic.endsWith("/E/speed")) {
                        vs.speed = val.asInt(0);
                    } else if (topic.endsWith("/E/track")) {
                        updateLapTimer(vs, val.path("trackID").asInt(-1));
                    }
                }
                refreshTable();
            }
        } catch (Exception ex) {
            log("Parse error on " + topic + ": " + ex.getMessage());
        }
    }

    private void updateLapTimer(VehicleState vs, int trackId) {
        if (trackId < 0) return;
        long now = Instant.now().toEpochMilli();
        if (vs.startTrackId < 0) {
            vs.startTrackId = trackId;
            vs.lapStartMs = now;
            log("[" + vs.id + "] Start marker set at trackID=" + trackId);
        } else if (trackId == vs.startTrackId && (now - vs.lapStartMs) > 2500) {
            long lapMs = now - vs.lapStartMs;
            vs.lapStartMs = now;
            vs.laps++;
            if (lapMs < vs.bestLapMs) vs.bestLapMs = lapMs;
            log(String.format("[%s] Lap %d: %.2fs (Best: %.2fs)", vs.id, vs.laps, lapMs / 1000.0, vs.bestLapMs / 1000.0));
        }
    }

    private void resetSelectedLap() {
        String vid = getSelectedVehicleId();
        if (vid == null) return;
        VehicleState vs = vehicles.get(vid);
        if (vs != null) {
            vs.startTrackId = -1;
            vs.lapStartMs = 0L;
            vs.bestLapMs = Long.MAX_VALUE;
            vs.laps = 0;
            refreshTable();
            log("[" + vid + "] Lap timer reset");
        }
    }

    private String getSelectedVehicleId() {
        Object item = vehicleCombo.getSelectedItem();
        if (item == null) return null;
        String id = item.toString().trim();
        return id.isEmpty() ? null : id;
    }

    private VehicleState registerVehicle(String vid) {
        boolean firstVehicle = vehicles.isEmpty();
        VehicleState vs = vehicles.computeIfAbsent(vid, id -> {
            if (vehicleComboModel.getIndexOf(id) == -1) {
                vehicleComboModel.addElement(id);
            }
            return new VehicleState(id);
        });
        if (firstVehicle && getSelectedVehicleId() == null) {
            vehicleCombo.setSelectedItem(vid);
        }
        return vs;
    }

    private void refreshTable() {
        tableModel.setRowCount(0);
        for (VehicleState vs : vehicles.values()) {
            String best = vs.bestLapMs == Long.MAX_VALUE ? "-" : String.format("%.2fs", vs.bestLapMs / 1000.0);
            String bat = vs.battery < 0 ? "-" : vs.battery + "%";
            tableModel.addRow(new Object[]{vs.id, vs.model, vs.status, vs.onTrack, bat, vs.speed, vs.laps, best});
        }
    }

    private void emitHostEvent(String action, Map<String, Object> payload) {
        String topic = "RemoteControl/U/" + rcId + "/E/hosts/" + action;
        try {
            MqttJson.publishIntent(client, topic, action, payload);
            log("Emitted " + action + " -> " + topic);
        } catch (Exception ex) {
            log("Failed to emit " + topic + ": " + ex.getMessage());
        }
    }

    private void emitForTargets(String action, Map<String, Object> payload) {
        emitForTargets(action, payload, true);
    }

    private void emitForTargets(String action, Map<String, Object> payload, boolean verbose) {
        if (applyAllCheck.isSelected()) {
            for (VehicleState vs : vehicles.values()) {
                if ("connected".equalsIgnoreCase(vs.status) || "connect".equals(action)) {
                    emitVehicleEvent(vs.id, action, payload, verbose);
                }
            }
        } else {
            String vid = getSelectedVehicleId();
            if (vid != null) {
                emitVehicleEvent(vid, action, payload, verbose);
            } else if (verbose) {
                log("No vehicle selected yet—click Discover ON or select a discovered vehicle.");
            }
        }
    }

    private void emitVehicleEvent(String vehicleId, String action, Map<String, Object> payload, boolean verbose) {
        String topic = "RemoteControl/U/" + rcId + "/E/vehicles/" + action + "/" + vehicleId;
        try {
            MqttJson.publishIntent(client, topic, action, payload);
            if (verbose) {
                log("Emitted " + action + " (" + vehicleId + ") -> " + topic);
            }
        } catch (Exception ex) {
            log("Failed to emit " + topic + ": " + ex.getMessage());
        }
    }

    private void log(String msg) {
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    public static void main(String[] args) {
        String rcId = args.length > 0 ? args[0] : "rc1";
        SwingUtilities.invokeLater(() -> {
            try {
                new RemoteControlGui(rcId).setVisible(true);
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
    }
}
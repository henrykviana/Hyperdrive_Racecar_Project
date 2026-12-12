import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class AutoPilotCar {

    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "065A320F";
        int maxVelocity = args.length > 1 ? Integer.parseInt(args[1]) : 450;
        int minVelocity = args.length > 2 ? Integer.parseInt(args[2]) : 150;
        int acceleration = args.length > 3 ? Integer.parseInt(args[3]) : 500;
        String pilotId = args.length > 4 ? args[4] : "pilot1";
        boolean disconnectOnStop = args.length > 5 ? Boolean.parseBoolean(args[5]) : true;

        String connectTopic = "AutoPilot/U/" + pilotId + "/E/connect/" + vehicleId;
        String speedTopic = "AutoPilot/U/" + pilotId + "/E/speed/" + vehicleId;
        String feedbackFilter = "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/#";

        AtomicBoolean connected = new AtomicBoolean(false);
        AtomicBoolean onTrack = new AtomicBoolean(true);
        AtomicBoolean delocalized = new AtomicBoolean(false);
        AtomicReference<Double> smoothedDrift = new AtomicReference<>(0.0);
        AtomicLong lastTelemetryMs = new AtomicLong(Instant.now().toEpochMilli());
        AtomicInteger startTrackId = new AtomicInteger(-1);
        AtomicLong lapStartMs = new AtomicLong(0L);
        AtomicInteger laps = new AtomicInteger(0);
        AtomicBoolean running = new AtomicBoolean(true);

        MqttAsyncClient client = (MqttAsyncClient) MqttJson.connect("autopilot-" + vehicleId);

        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                String raw = new String(message.getPayload(), StandardCharsets.UTF_8);
                if (raw.isBlank()) return;

                try {
                    JsonNode root = MqttJson.MAPPER.readTree(raw);
                    JsonNode val = root.path("value");
                    JsonNode targetNode = val.isMissingNode() || val.isNull() ? root : val;
                    lastTelemetryMs.set(Instant.now().toEpochMilli());

                    if (topic.endsWith("/status")) {
                        connected.set("connected".equalsIgnoreCase(targetNode.asText("")));
                    } else if (topic.endsWith("/connection")) {
                        connected.set(targetNode.asBoolean(connected.get()));
                    } else if (topic.endsWith("/onTrack")) {
                        onTrack.set(targetNode.asBoolean(true));
                    } else if (topic.endsWith("/delocalized")) {
                        delocalized.set(targetNode.asBoolean(false));
                    } else if (topic.endsWith("/lineDrift")) {
                        int rawDrift = targetNode.isObject()
                            ? targetNode.path("drift").asInt(targetNode.path("value").asInt(0))
                            : targetNode.asInt(0);
                        int clamped = Math.max(0, Math.min(255, rawDrift));
                        // Exponential moving average (alpha = 0.35) to smooth sensor jitter
                        double prev = smoothedDrift.get();
                        smoothedDrift.set(prev + 0.35 * (clamped - prev));
                    } else if (topic.endsWith("/track")) {
                        int trackId = targetNode.path("trackID").asInt(-1);
                        if (trackId >= 0) {
                            long now = Instant.now().toEpochMilli();
                            if (startTrackId.get() < 0) {
                                startTrackId.set(trackId);
                                lapStartMs.set(now);
                                System.out.println("[AutoPilot] Lap start marker set at trackID=" + trackId);
                            } else if (trackId == startTrackId.get() && (now - lapStartMs.get()) > 2500) {
                                long lapMs = now - lapStartMs.get();
                                lapStartMs.set(now);
                                int lapNum = laps.incrementAndGet();
                                System.out.printf("[AutoPilot] Completed lap %d in %.2fs%n", lapNum, lapMs / 1000.0);
                            }
                        }
                    }
                } catch (Exception ex) {
                    System.err.println("[AutoPilot] Bad payload on " + topic + ": " + ex.getMessage());
                }
            }

            @Override public void disconnected(MqttDisconnectResponse r) {}
            @Override public void mqttErrorOccurred(MqttException ex) {}
            @Override public void deliveryComplete(IMqttToken token) {}
            @Override public void connectComplete(boolean reconnect, String uri) {}
            @Override public void authPacketArrived(int reasonCode, MqttProperties properties) {}
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            running.set(false);
            try {
                MqttJson.publishIntent(client, speedTopic, "speed", Map.of("velocity", 0, "acceleration", 1000));
                System.out.println("\n[AutoPilot] Stopped " + vehicleId);
                if (disconnectOnStop) {
                    MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", false));
                    System.out.println("[AutoPilot] Disconnected " + vehicleId + " -> " + connectTopic);
                    Thread.sleep(200);
                }
                MqttJson.disconnect(client);
            } catch (Exception ignored) {}
        }));

        client.subscribe(feedbackFilter, 1).waitForCompletion();

        // Connect car via AutoPilot event topic (routed by DynamicBridge)
        MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", true));
        System.out.println("[AutoPilot] Connect -> " + connectTopic);
        Thread.sleep(1500);

        int lastSentVelocity = Integer.MIN_VALUE;
        long lastReconnectAttemptMs = 0L;

        while (running.get()) {
            long now = Instant.now().toEpochMilli();
            boolean staleTelemetry = (now - lastTelemetryMs.get()) > 2000;
            double drift = smoothedDrift.get();

            // If the car dropped off-track/delocalized and hasn't reconnected, try re-connecting every 3s
            if (!connected.get() && (now - lastReconnectAttemptMs) > 3000) {
                lastReconnectAttemptMs = now;
                MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", true));
                System.out.println("[AutoPilot] Re-requesting connect=true -> " + connectTopic);
            }

            int targetVelocity;
            if (!onTrack.get() || delocalized.get() || staleTelemetry) {
                // Slow down smoothly toward minVelocity while off-track or reacquiring
                targetVelocity = minVelocity;
            } else {
                double ratio = Math.min(255.0, Math.max(0.0, drift)) / 255.0;
                targetVelocity = (int) Math.round(maxVelocity - ratio * (maxVelocity - minVelocity));
            }

            targetVelocity = Math.max(-100, Math.min(1000, targetVelocity));

            if (lastSentVelocity == Integer.MIN_VALUE || Math.abs(targetVelocity - lastSentVelocity) >= 12) {
                MqttJson.publishIntent(
                    client,
                    speedTopic,
                    "speed",
                    Map.of("velocity", targetVelocity, "acceleration", acceleration)
                );
                lastSentVelocity = targetVelocity;
                System.out.printf("[AutoPilot] connected=%s drift=%.1f onTrack=%s deloc=%s -> velocity=%d%n",
                    connected.get(), drift, onTrack.get(), delocalized.get(), targetVelocity);
            }

            Thread.sleep(100);
        }
    }
}
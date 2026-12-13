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

public class PitStopCar {

    private enum PitState {
        RACING,
        ENTERING_PIT,
        REFUELING,
        EXITING_PIT
    }

    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "065A320F";
        int maxVelocity = args.length > 1 ? Integer.parseInt(args[1]) : 450;
        int minVelocity = args.length > 2 ? Integer.parseInt(args[2]) : 150;
        int acceleration = args.length > 3 ? Integer.parseInt(args[3]) : 500;
        String pilotId = args.length > 4 ? args[4] : "pilot1";
        boolean disconnectOnStop = args.length > 5 ? Boolean.parseBoolean(args[5]) : true;
        int lapsBeforePit = args.length > 6 ? Integer.parseInt(args[6]) : 3;
        double pitOffset = args.length > 7 ? Double.parseDouble(args[7]) : 40.0;
        long pitDurationMs = args.length > 8 ? Long.parseLong(args[8]) : 4000L;

        String connectTopic = "AutoPilot/U/" + pilotId + "/E/connect/" + vehicleId;
        String speedTopic = "AutoPilot/U/" + pilotId + "/E/speed/" + vehicleId;
        String laneTopic = "AutoPilot/U/" + pilotId + "/E/lane/" + vehicleId;
        String lightsTopic = "AutoPilot/U/" + pilotId + "/E/lights/" + vehicleId;
        String feedbackFilter = "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/#";

        AtomicBoolean connected = new AtomicBoolean(false);
        AtomicBoolean onTrack = new AtomicBoolean(true);
        AtomicBoolean delocalized = new AtomicBoolean(false);
        AtomicReference<Double> smoothedDrift = new AtomicReference<>(0.0);
        AtomicLong lastTelemetryMs = new AtomicLong(Instant.now().toEpochMilli());
        AtomicInteger startTrackId = new AtomicInteger(-1);
        AtomicLong lapStartMs = new AtomicLong(0L);
        AtomicInteger laps = new AtomicInteger(0);
        AtomicBoolean pitRequested = new AtomicBoolean(false);
        AtomicBoolean running = new AtomicBoolean(true);

        MqttAsyncClient client = (MqttAsyncClient) MqttJson.connect("pitstop-" + vehicleId);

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
                        double prev = smoothedDrift.get();
                        smoothedDrift.set(prev + 0.35 * (clamped - prev));
                    } else if (topic.endsWith("/track")) {
                        int trackId = targetNode.path("trackID").asInt(-1);
                        if (trackId >= 0) {
                            long now = Instant.now().toEpochMilli();
                            if (startTrackId.get() < 0) {
                                startTrackId.set(trackId);
                                lapStartMs.set(now);
                                System.out.println("[PitStop] Lap start marker set at trackID=" + trackId);
                            } else if (trackId == startTrackId.get() && (now - lapStartMs.get()) > 2500) {
                                long lapMs = now - lapStartMs.get();
                                lapStartMs.set(now);
                                int lapNum = laps.incrementAndGet();
                                System.out.printf("[PitStop] Completed lap %d in %.2fs%n", lapNum, lapMs / 1000.0);
                                if (lapsBeforePit > 0 && lapNum % lapsBeforePit == 0) {
                                    pitRequested.set(true);
                                    System.out.println("[PitStop] Pitstop triggered after lap " + lapNum);
                                }
                            }
                        }
                    }
                } catch (Exception ex) {
                    System.err.println("[PitStop] Bad payload on " + topic + ": " + ex.getMessage());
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
                System.out.println("\n[PitStop] Stopped " + vehicleId);
                if (disconnectOnStop) {
                    MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", false));
                    System.out.println("[PitStop] Disconnected " + vehicleId + " -> " + connectTopic);
                    Thread.sleep(200);
                }
                MqttJson.disconnect(client);
            } catch (Exception ignored) {}
        }));

        client.subscribe(feedbackFilter, 1).waitForCompletion();

        MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", true));
        System.out.println("[PitStop] Connect -> " + connectTopic);
        Thread.sleep(1500);

        PitState state = PitState.RACING;
        long stateEnteredMs = Instant.now().toEpochMilli();
        int lastSentVelocity = Integer.MIN_VALUE;
        long lastReconnectAttemptMs = 0L;

        while (running.get()) {
            long now = Instant.now().toEpochMilli();
            boolean staleTelemetry = (now - lastTelemetryMs.get()) > 2000;
            double drift = smoothedDrift.get();

            if (!connected.get() && (now - lastReconnectAttemptMs) > 3000) {
                lastReconnectAttemptMs = now;
                MqttJson.publishIntent(client, connectTopic, "connect", Map.of("value", true));
                System.out.println("[PitStop] Re-requesting connect=true -> " + connectTopic);
            }

            if (state == PitState.RACING && pitRequested.getAndSet(false)) {
                state = PitState.ENTERING_PIT;
                stateEnteredMs = now;
                int pitEntryVel = Math.max(120, Math.min(maxVelocity, minVelocity + 120));
                MqttJson.publishIntent(client, laneTopic, "lane", Map.of(
                    "velocity", pitEntryVel,
                    "acceleration", Math.min(1000, acceleration),
                    "offset", pitOffset,
                    "offsetFromCenter", pitOffset
                ));
                lastSentVelocity = pitEntryVel;
                System.out.printf("[PitStop] ENTERING_PIT -> lane offset=%.1f vel=%d%n", pitOffset, pitEntryVel);
            } else if (state == PitState.ENTERING_PIT && (now - stateEnteredMs) >= 1800) {
                state = PitState.REFUELING;
                stateEnteredMs = now;
                MqttJson.publishIntent(client, speedTopic, "speed", Map.of("velocity", 0, "acceleration", 1000));
                MqttJson.publishIntent(client, lightsTopic, "lights", Map.of(
                    "engineGreen", Map.of("effect", "pulse", "start", 0, "end", 15, "frequency", 40)
                ));
                lastSentVelocity = 0;
                System.out.printf("[PitStop] REFUELING for %dms...%n", pitDurationMs);
            } else if (state == PitState.REFUELING && (now - stateEnteredMs) >= pitDurationMs) {
                state = PitState.EXITING_PIT;
                stateEnteredMs = now;
                MqttJson.publishIntent(client, lightsTopic, "lights", Map.of(
                    "engineGreen", Map.of("effect", "off", "start", 0, "end", 0, "frequency", 0)
                ));
                int exitVel = Math.max(120, Math.min(maxVelocity, minVelocity + 120));
                MqttJson.publishIntent(client, laneTopic, "lane", Map.of(
                    "velocity", exitVel,
                    "acceleration", Math.min(1000, acceleration),
                    "offset", 0.0,
                    "offsetFromCenter", 0.0
                ));
                lastSentVelocity = exitVel;
                System.out.printf("[PitStop] EXITING_PIT -> lane offset=0.0 vel=%d%n", exitVel);
            } else if (state == PitState.EXITING_PIT && (now - stateEnteredMs) >= 1800) {
                state = PitState.RACING;
                stateEnteredMs = now;
                System.out.println("[PitStop] Back to RACING");
            }

            if (state == PitState.RACING) {
                int targetVelocity;
                if (!onTrack.get() || delocalized.get() || staleTelemetry) {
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
                    System.out.printf("[PitStop] connected=%s drift=%.1f onTrack=%s deloc=%s -> velocity=%d%n",
                        connected.get(), drift, onTrack.get(), delocalized.get(), targetVelocity);
                }
            }

            Thread.sleep(200);
        }
    }
}
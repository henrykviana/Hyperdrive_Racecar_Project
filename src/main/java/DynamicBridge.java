import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class DynamicBridge {

    public record RouteRule(
        String sourceTopic,
        String targetTopicTemplate,
        String fallbackIntentType,
        boolean extractLastSegmentAsVehicleId
    ) {}

    private static final List<RouteRule> ROUTES = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        String bridgeId = args.length > 0 ? args[0] : "rc_bridge";
        String configTopic = "Bridge/U/" + bridgeId + "/I/configure";

        MqttAsyncClient client = (MqttAsyncClient) MqttJson.connect("bridge-" + bridgeId);

        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                try {
                    String raw = new String(message.getPayload(), StandardCharsets.UTF_8);
                    if (raw.isBlank()) {
                        System.err.println("[Bridge] Ignored empty payload on " + topic);
                        return;
                    }

                    JsonNode root = MqttJson.MAPPER.readTree(raw);

                    if (topic.equals(configTopic)) {
                        applyRouteConfig(client, root);
                        return;
                    }

                    routeEvent(client, topic, root);
                } catch (Exception ex) {
                    System.err.println("[Bridge] Error handling " + topic + ": " + ex.getMessage());
                }
            }

            @Override
            public void disconnected(MqttDisconnectResponse response) {
                System.err.println("[Bridge] Disconnected: " + (response != null ? response.getReasonString() : "unknown"));
            }

            @Override
            public void mqttErrorOccurred(MqttException exception) {
                System.err.println("[Bridge] MQTT error: " + exception.getMessage());
            }

            @Override public void deliveryComplete(IMqttToken token) {}
            @Override public void connectComplete(boolean reconnect, String serverURI) {
                System.out.println("[Bridge] Connected to " + serverURI + " (reconnect=" + reconnect + ")");
            }
            @Override public void authPacketArrived(int reasonCode, MqttProperties properties) {}
        });

        client.subscribe(configTopic, 1).waitForCompletion();
        System.out.println("[Bridge] Started (" + bridgeId + "). Waiting for routes on " + configTopic + "...");
        Thread.currentThread().join();
    }

    private static void applyRouteConfig(MqttAsyncClient client, JsonNode root) throws Exception {
        JsonNode routesNode = root.path("payload").path("routes");
        if (!routesNode.isArray()) {
            System.err.println("[Bridge] Invalid route config: missing payload.routes array");
            return;
        }

        ROUTES.clear();
        for (JsonNode node : routesNode) {
            String source = node.path("sourceTopic").asText("");
            String target = node.path("targetTopicTemplate").asText("");
            String fallbackType = node.path("fallbackIntentType").asText("");
            boolean extractVehicleId = node.path("extractLastSegmentAsVehicleId").asBoolean(false);

            if (source.isBlank() || target.isBlank()) {
                continue;
            }

            RouteRule rule = new RouteRule(source, target, fallbackType, extractVehicleId);
            ROUTES.add(rule);
            client.subscribe(source, 1).waitForCompletion();
            System.out.println("[Bridge] Registered route: " + source + " -> " + target);
        }
    }

    private static void routeEvent(MqttAsyncClient client, String topic, JsonNode root) throws Exception {
        String type = root.path("type").asText("");
        JsonNode payloadNode = root.path("payload");
        if (payloadNode.isMissingNode() || payloadNode.isNull()) {
            JsonNode valueNode = root.path("value");
            payloadNode = !valueNode.isMissingNode() ? valueNode : root;
        }
        Object payloadObj = MqttJson.MAPPER.convertValue(payloadNode, Object.class);

        String[] topicParts = topic.split("/");

        for (RouteRule rule : ROUTES) {
            if (mqttTopicMatches(rule.sourceTopic(), topic)) {
                String intentType = !type.isBlank() ? type : rule.fallbackIntentType();
                String targetTopic = resolveTargetTemplate(rule.targetTopicTemplate(), topicParts, rule.extractLastSegmentAsVehicleId());

                MqttJson.publishIntent(client, targetTopic, intentType, payloadObj);
                System.out.println("[Bridge] " + topic + " => " + targetTopic + " (" + intentType + ")");
            }
        }
    }

    private static String resolveTargetTemplate(
        String template,
        String[] topicParts,
        boolean extractLastSegmentAsVehicleId
    ) {
        String resolved = template;

        // Optional convention if topic has .../U/{id}/...
        if (topicParts.length > 2 && "U".equals(topicParts[1])) {
            resolved = resolved.replace("{rcId}", topicParts[2]);
        }
        if (extractLastSegmentAsVehicleId && topicParts.length > 0) {
            resolved = resolved.replace("{vehicleId}", topicParts[topicParts.length - 1]);
        }
        return resolved;
    }

    // Standard MQTT topic filter matcher supporting '+' (single level) and '#' (multi-level trailing wildcard)
    private static boolean mqttTopicMatches(String filter, String topic) {
        if ("#".equals(filter)) {
            return true;
        }
        String[] filterLevels = filter.split("/", -1);
        String[] topicLevels = topic.split("/", -1);

        for (int i = 0; i < filterLevels.length; i++) {
            String f = filterLevels[i];
            if ("#".equals(f)) {
                return i == filterLevels.length - 1;
            }
            if (i >= topicLevels.length) {
                return false;
            }
            if (!"+".equals(f) && !f.equals(topicLevels[i])) {
                return false;
            }
        }
        return filterLevels.length == topicLevels.length;
    }
}
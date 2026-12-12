import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public class DynamicBridge {

    public static void main(String[] args) throws Exception {
        String hostId = args.length > 0 ? args[0] : "hyperdrive";
        String callerId = args.length > 1 ? args[1] : "rc_bridge";

        MqttAsyncClient client = (MqttAsyncClient) MqttJson.connect("rc-bridge");

        client.setCallback(new MqttCallback() {
            @Override
            public void messageArrived(String topic, MqttMessage message) {
                try {
                    String raw = new String(message.getPayload(), StandardCharsets.UTF_8);
                    System.out.println("[Bridge] Received on " + topic + ": " + raw);

                    if (raw.isBlank()) {
                        System.err.println("[Bridge] Empty payload on " + topic);
                        return;
                    }

                    JsonNode root = MqttJson.MAPPER.readTree(raw);
                    String type = root.path("type").asText("");
                    JsonNode payloadNode = root.path("payload");

                    Object payloadObj = payloadNode.isMissingNode() || payloadNode.isNull()
                        ? Map.of()
                        : MqttJson.MAPPER.convertValue(payloadNode, Object.class);
                    
                    if (topic.endsWith("/E/hosts/discover")) {
                        String targetTopic = "Anki/Hosts/U/" + hostId + "/I/" + callerId;
                        String intentType = type.isBlank() ? "discover" : type;
                        MqttJson.publishIntent(client, targetTopic, intentType, payloadObj);
                        System.out.println("[Bridge] Forwarded " + intentType + " -> " + targetTopic);
                        return;
                    }

                    // Expected topic: RemoteControl/U/{rcId}/E/vehicles/{action}/{vehicleId}
                    String[] parts = topic.split("/");
                    if (parts.length >= 7 && "vehicles".equals(parts[4])) {
                        String action = parts[5];
                        String vehicleId = parts[6];
                        String intentType = type.isBlank() ? action : type;

                        String targetTopic = "Anki/Vehicles/U/" + vehicleId + "/I/" + callerId;
                        MqttJson.publishIntent(client, targetTopic, intentType, payloadObj);
                        System.out.println("[Bridge] Forwarded " + intentType + " (" + vehicleId + ") -> " + targetTopic);
                    }
                } catch (Exception ex) {
                    System.err.println("[Bridge] Error handling " + topic + ": " + ex.getMessage());
                }
            }

            @Override
            public void disconnected(MqttDisconnectResponse response) {
                System.err.println("[Bridge] Disconnected: " + response.getReasonString());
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

        client.subscribe("RemoteControl/U/+/E/hosts/discover", 1).waitForCompletion();
        client.subscribe("RemoteControl/U/+/E/vehicles/connect/+", 1).waitForCompletion();
        client.subscribe("RemoteControl/U/+/E/vehicles/lights/+", 1).waitForCompletion();
        client.subscribe("RemoteControl/U/+/E/vehicles/speed/+", 1).waitForCompletion();

        System.out.println("[Bridge] Listening for RemoteControl events and forwarding to " + hostId + " intents...");
        Thread.currentThread().join();
    }
}
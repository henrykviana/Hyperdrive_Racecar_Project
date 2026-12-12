import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.mqttv5.client.IMqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

final class MqttJson {
    static final ObjectMapper MAPPER = new ObjectMapper();

    static IMqttAsyncClient connect(String prefix) throws Exception {
        String broker = System.getProperty("mqtt.broker", "tcp://10.42.0.1:1883");
        MqttAsyncClient client = new MqttAsyncClient(
            broker, prefix + "-" + UUID.randomUUID(), new MemoryPersistence()
        );
        client.connect().waitForCompletion();
        return client;
    }

    static void publishIntent(IMqttAsyncClient client, String topic, String type, Object payload) throws Exception {
        String json = MAPPER.writeValueAsString(Map.of("type", type, "payload", payload));
        MqttMessage msg = new MqttMessage(json.getBytes(StandardCharsets.UTF_8));
        msg.setQos(1);
        client.publish(topic, msg).waitForCompletion();
    }

    static void disconnect(IMqttAsyncClient client) throws Exception {
        client.disconnect().waitForCompletion();
        client.close();
    }
}
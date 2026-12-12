import java.util.Map;

// Turns discovery on by publishing a discover event on RemoteControl/U/{rcId}/E/hosts/discover
public class DiscoverOn {
    public static void main(String[] args) throws Exception {
        String rcId = args.length > 0 ? args[0] : "rc1";
        var client = MqttJson.connect("rc-discover");
        String topic = "RemoteControl/U/" + rcId + "/E/hosts/discover";

        MqttJson.publishIntent(client, topic, "discover", Map.of("value", true));
        System.out.println("Published discover=true to " + topic);

        MqttJson.disconnect(client);
    }
}
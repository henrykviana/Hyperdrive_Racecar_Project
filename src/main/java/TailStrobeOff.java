import java.util.Map;

public class TailStrobeOff {
    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "DDF65009";
        String rcId = args.length > 1 ? args[1] : "rc1";
        var client = MqttJson.connect("rc-lights-off");
        String topic = "RemoteControl/U/" + rcId + "/E/vehicles/lights/" + vehicleId;

        var payload = Map.of(
            "tail", Map.of("effect", "off", "start", 0, "end", 0, "frequency", 0)
        );
        MqttJson.publishIntent(client, topic, "lights", payload);
        System.out.println("Published tail off to " + topic);

        MqttJson.disconnect(client);
    }
}
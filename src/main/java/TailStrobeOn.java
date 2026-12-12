import java.util.Map;

public class TailStrobeOn {
    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "DDF65009";
        String rcId = args.length > 1 ? args[1] : "rc1";
        String status = args.length > 2 ? args[2] : "strobe";
        
        var client = MqttJson.connect("rc-strobe");
        // String topic = "Anki/Vehicles/U/" + vehicleId + "/I/rc_lights";
        String topic = "RemoteControl/U/" + rcId + "/E/vehicles/lights/" + vehicleId;

        var payload = Map.of(
            "tail", Map.of("effect", status, "start", 15, "end", 0, "frequency", 100)
        );
        MqttJson.publishIntent(client, topic, "lights", payload);
        System.out.println("Published tail " + status + " to " + topic);

        MqttJson.disconnect(client);
    }
}
import java.util.Map;

public class SetSpeed {
    public static void main(String[] args) throws Exception {
        int velocity = args.length > 0 ? Integer.parseInt(args[0]) : 300;
        int acceleration = args.length > 1 ? Integer.parseInt(args[1]) : 500;
        String vehicleId = args.length > 2 ? args[2] : "065A320F";
        String rcId = args.length > 3 ? args[3] : "rc1";

        var client = MqttJson.connect("rc-speed");
        String eventTopic = "RemoteControl/U/" + rcId + "/E/vehicles/speed/" + vehicleId;

        Map<String, Object> payload = Map.of(
            "velocity", velocity,
            "acceleration", acceleration
        );

        MqttJson.publishIntent(client, eventTopic, "speed", payload);
        System.out.println("Emitted velocity=" + velocity + " (acceleration=" + acceleration + ") event on " + eventTopic);

        MqttJson.disconnect(client);
    }
}
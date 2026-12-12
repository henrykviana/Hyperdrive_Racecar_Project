import java.util.Map;

// Connects to a given vehicle ID (default DDF65009) by publishing on RemoteControl/U/{rcId}/E/vehicles/connect/{vehicleId}
public class ConnectCar {
    public static void main(String[] args) throws Exception {
        String status = args.length > 0 ? args[0] : "true";
        String vehicleId = args.length > 1 ? args[1] : "065A320F";
        String rcId = args.length > 2 ? args[2] : "rc1";
        

        var client = MqttJson.connect("rc-connect");
        // String topic = "Anki/Vehicles/U/" + vehicleId + "/I/rc_connect";
        String topic = "RemoteControl/U/" + rcId + "/E/vehicles/connect/" + vehicleId;

        MqttJson.publishIntent(client, topic, "connect", Map.of("value", Boolean.parseBoolean(status)));
        System.out.println("Published connect=" + status + " to " + topic);

        MqttJson.disconnect(client);
    }
}
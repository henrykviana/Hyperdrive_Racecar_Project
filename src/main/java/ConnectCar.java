import java.util.Map;

// Connects to a given vehicle ID (default DDF65009) by publishing on RemoteControl/U/{rcId}/E/vehicles/connect/{vehicleId}
public class ConnectCar {
    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "DDF65009";
        String status = args.length > 1 ? args[1] : "true";
        var client = MqttJson.connect("rc-connect");
        String topic = "Anki/Vehicles/U/" + vehicleId + "/I/rc_connect";

        MqttJson.publishIntent(client, topic, "connect", Map.of("value", Boolean.parseBoolean(status)));
        System.out.println("Published connect=" + status + " to " + topic);

        MqttJson.disconnect(client);
    }
}
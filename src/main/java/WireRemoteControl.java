import java.util.Map;

// Orchestrator that sends the *Subscription intents so the Host and Vehicle subscribe to your RemoteControl event topics without hardcoding them inside the action programs
public class WireRemoteControl {
    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "DDF65009";
        String hostId = args.length > 1 ? args[1] : "hyperdrive";
        String callerId = args.length > 2 ? args[2] : "rc_orchestrator";
        String rcPattern = "RemoteControl/U/+/E/";

        var client = MqttJson.connect("rc-wire");

        MqttJson.publishIntent(
            client,
            "Anki/Hosts/U/" + hostId + "/I/" + callerId,
            "discoverSubscription",
            Map.of("topic", rcPattern + "hosts/discover", "subscribe", true)
        );

        // Wire Vehicle intents -> RemoteControl vehicle event topics
        String vehicleI = "Anki/Vehicles/U/" + vehicleId + "/I/" + callerId;
        MqttJson.publishIntent(
            client,
            vehicleI,
            "connectSubscription",
            Map.of("topic", rcPattern + "vehicles/connect/#", "subscribe", true)
        );
        
        MqttJson.publishIntent(
            client,
            vehicleI,
            "lightsSubscription",
            Map.of("topic", rcPattern + "vehicles/lights/#", "subscribe", true)
        );

        System.out.println("Wired discover, connect, and lights subscriptions for " + vehicleId + "on host " + hostId + " with callerId " + callerId);
        MqttJson.disconnect(client);
    }
}
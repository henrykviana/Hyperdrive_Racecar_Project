import java.util.Map;
import java.util.List;

// Orchestrator that sends the *Subscription intents so the Host and Vehicle subscribe to your RemoteControl event topics without hardcoding them inside the action programs
public class WireRemoteControl {
    public static void main(String[] args) throws Exception {
        String useBridge = args.length > 0 ? args[0] : "true";
        String vehicleId = args.length > 1 ? args[1] : "065A320F";
        String hostId = args.length > 2 ? args[2] : "hyperdrive";
        String callerId = args.length > 3 ? args[3] : "rc_orchestrator";
        String bridgeId = args.length > 4 ? args[4] : "rc_bridge";
        String pilotId = args.length > 5 ? args[5] : "pilot1";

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
        MqttJson.publishIntent(
            client,
            vehicleI,
            "speedSubscription",
            Map.of("topic", rcPattern + "vehicles/speed/#", "subscribe", true)
        );

        // Subscribe vehicle to AutoPilot lane & lights event topics
        MqttJson.publishIntent(
            client,
            vehicleI,
            "laneSubscription",
            Map.of("topic", "AutoPilot/U/+/E/lane/#", "subscribe", true)
        );
        MqttJson.publishIntent(
            client,
            vehicleI,
            "lightsSubscription",
            Map.of("topic", "AutoPilot/U/+/E/lights/#", "subscribe", true)
        );

        if (!Boolean.parseBoolean(useBridge)) {
            System.out.println("Wired Anki subscriptions without DynamicBridge");
            MqttJson.disconnect(client);
            return;
        }

        // Push dynamic forwarding routes to DynamicBridge
        List<Map<String, Object>> routes = List.of(
            Map.of(
                "sourceTopic", rcPattern + "hosts/discover",
                "targetTopicTemplate", "Anki/Hosts/U/" + hostId + "/I/" + bridgeId,
                "fallbackIntentType", "discover",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", rcPattern + "vehicles/connect/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "connect",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", rcPattern + "vehicles/lights/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "lights",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", rcPattern + "vehicles/speed/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "speed",
                "extractLastSegmentAsVehicleId", true
            ),  
            Map.of(
                "sourceTopic", "AutoPilot/U/+/E/connect/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "connect",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", "AutoPilot/U/+/E/speed/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "speed",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/S/status",
                "targetTopicTemplate", "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/status",
                "fallbackIntentType", "status",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/S/onTrack",
                "targetTopicTemplate", "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/onTrack",
                "fallbackIntentType", "onTrack",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/connection",
                "targetTopicTemplate", "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/connection",
                "fallbackIntentType", "connection",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/delocalized",
                "targetTopicTemplate", "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/delocalized",
                "fallbackIntentType", "delocalized",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/lineDrift",
                "targetTopicTemplate", "AutoPilot/U/" + pilotId + "/E/telemetry/" + vehicleId + "/lineDrift",
                "fallbackIntentType", "lineDrift",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "AutoPilot/U/+/E/lane/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "lane",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", "AutoPilot/U/+/E/lights/+",
                "targetTopicTemplate", "Anki/Vehicles/U/{vehicleId}/I/" + bridgeId,
                "fallbackIntentType", "lights",
                "extractLastSegmentAsVehicleId", true
            )
        );

        String bridgeConfigTopic = "Bridge/U/" + bridgeId + "/I/configure";
        MqttJson.publishIntent(
            client,
            bridgeConfigTopic,
            "routes",
            Map.of("routes", routes)
        );

        System.out.println("Wired Anki subscriptions and pushed " + routes.size() + " routes to " + bridgeConfigTopic);
        MqttJson.disconnect(client);
    }
}
import java.util.Map;
import java.util.List;

// Orchestrator that sends the *Subscription intents so the Host and Vehicle subscribe to your RemoteControl event topics without hardcoding them inside the action programs
public class Orchestrator {
    public static void main(String[] args) throws Exception {
        String vehicleId = args.length > 0 ? args[0] : "065A320F";
        String pattern = args.length > 1 ? args[1] : "AutoPilot"; //RemoteControl, AutoPilot, PitStop, etc.
        String useBridge = args.length > 2 ? args[2] : "true";
        String hostId = args.length > 3 ? args[3] : "hyperdrive";
        String callerId = args.length > 4 ? args[4] : "rc_orchestrator";
        String bridgeId = args.length > 5 ? args[5] : "rc_bridge";
        String pilotId = args.length > 6 ? args[6] : "pilot1";


        var client = MqttJson.connect("wire");
        MqttJson.publishIntent(
            client,
            "Anki/Hosts/U/" + hostId + "/I/" + callerId,
            "discoverSubscription",
            Map.of("topic", pattern + "/U/+/E/" + "hosts/discover", "subscribe", true)
        );

        // Wire Vehicle intents -> RemoteControl vehicle event topics
        String vehicleI = "Anki/Vehicles/U/" + vehicleId + "/I/" + callerId;
        MqttJson.publishIntent(
            client,
            vehicleI,
            "connectSubscription",
            Map.of("topic", pattern + "/U/+/E/" + "vehicles/connect/#", "subscribe", true)
        );
        MqttJson.publishIntent(
            client,
            vehicleI,
            "lightsSubscription",
            Map.of("topic", pattern + "/U/+/E/" + "vehicles/lights/#", "subscribe", true)
        );
        MqttJson.publishIntent(
            client,
            vehicleI,
            "speedSubscription",
            Map.of("topic", pattern + "/U/+/E/" + "vehicles/speed/#", "subscribe", true)
        );

        // Subscribe vehicle to AutoPilot lane & lights event topics
        MqttJson.publishIntent(
            client,
            vehicleI,
            "laneSubscription",
            Map.of("topic", pattern + "/U/+/E/lane/#", "subscribe", true)
        );
        MqttJson.publishIntent(
            client,
            vehicleI,
            "lightsSubscription",
            Map.of("topic", pattern + "/U/+/E/lights/#", "subscribe", true)
        );

        if (Boolean.parseBoolean(useBridge)) {
            System.out.println("Wired Anki subscriptions using DynamicBridge");
            MqttJson.disconnect(client);
            return;
        }

        // Push dynamic forwarding routes to DynamicBridge
        List<Map<String, Object>> routes = List.of(
            Map.of(
                "sourceTopic", pattern + "/U/+/E/" + "hosts/discover",
                "targetTopicTemplate", "Anki/Hosts/U/" + hostId + "/I/" + bridgeId,
                "fallbackIntentType", "discover",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/" + "vehicles/connect/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId +"/I/" + bridgeId,
                "fallbackIntentType", "connect",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/" + "vehicles/lights/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
                "fallbackIntentType", "lights",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/" + "vehicles/speed/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
                "fallbackIntentType", "speed",
                "extractLastSegmentAsVehicleId", true
            ),  
            Map.of(
                "sourceTopic", pattern + "/U/+/E/connect/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
                "fallbackIntentType", "connect",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/speed/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
                "fallbackIntentType", "speed",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/S/status",
                "targetTopicTemplate", pattern + "/U/" + pilotId + "/E/telemetry/" + vehicleId + "/status",
                "fallbackIntentType", "status",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/S/onTrack",
                "targetTopicTemplate", pattern + "/U/" + pilotId + "/E/telemetry/" + vehicleId + "/onTrack",
                "fallbackIntentType", "onTrack",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/connection",
                "targetTopicTemplate", pattern + "/U/" + pilotId + "/E/telemetry/" + vehicleId + "/connection",
                "fallbackIntentType", "connection",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/delocalized",
                "targetTopicTemplate", pattern + "/U/" + pilotId + "/E/telemetry/" + vehicleId + "/delocalized",
                "fallbackIntentType", "delocalized",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", "Anki/Vehicles/U/" + vehicleId + "/E/lineDrift",
                "targetTopicTemplate", pattern + "/U/" + pilotId + "/E/telemetry/" + vehicleId + "/lineDrift",
                "fallbackIntentType", "lineDrift",
                "extractLastSegmentAsVehicleId", false
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/lane/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
                "fallbackIntentType", "lane",
                "extractLastSegmentAsVehicleId", true
            ),
            Map.of(
                "sourceTopic", pattern + "/U/+/E/lights/+",
                "targetTopicTemplate", "Anki/Vehicles/U/" + vehicleId + "/I/" + bridgeId,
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
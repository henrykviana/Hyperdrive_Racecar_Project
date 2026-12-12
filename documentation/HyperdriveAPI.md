# Hyperdrive API
The API is supports a message-driven-architecture as well as an event-driven-architecture.
Hence, either one connects and controls the provided services by writing the commands as an intent, or by providing per command event-topics as dynamic intent providers.

Please note, that in any case, one has to adopt the message-structure per intent command.


## Topic Structure

```
Anki/
  Hosts/
    D/ 
    U/
      I/
        {callerID} <HostIntent> [Receive] //Note: for all hostIDs
      {hostID}/
        I/
          {callerID} <HostIntent> [Receive]
        S/
          online <OnlineStatus> [Send]
          intended/
            discover <DiscoverIntentStatus> [Send]
            discoverSubscription <DiscoverSubscriptionIntentStatus> [Send]
          discover <DiscoverStatus> [Send]
          DIT/
            discoverSubscription <DiscoverSubscriptionStatus> [Send]
        E/ 
          scanning <ScanningEvent> [Send]
          vehicle/
            discovered/
              {vehicleID} <VehicleDiscoveredEvent>... [Send]
  Vehicles/
    D/ 
    U/
      I/
        {callerID} <VehicleIntent> [Receive] // Note: for all vehicleIDs
      {vehicleID}/
        I/
          {callerID} <VehicleIntent> [Receive]
        S/ 
          online <OnlineStatus> [Send]
          intended/
            connect <ConnectIntentStatus> [Send]
            lights <LightsIntentStatus> [Send]
            lane <LaneIntentStatus> [Send]
            speed <SpeedIntentStatus> [Send]
            cancelLane <CancelLaneIntentStatus> [Send]
            connectSubscription <ConnectSubscriptionIntentStatus> [Send]            
            lightsSubscription <LightsSubscriptionIntentStatus> [Send]
            laneSubscription <LaneSubscriptionIntentStatus> [Send]
            speedSubscription <SpeedSubscriptionIntentStatus> [Send]
            cancelLaneSubscription <CancelLaneSubscriptionIntentStatus> [Send]
          status <StatusStatus> [Send]
          DIT/
            connectSubscription <ConnectSubscriptionStatus> [Send]
            lightsSubscription <LightsSubscriptionStatus> [Send]
            laneSubscription <LaneSubscriptionStatus> [Send]
            speedSubscription <SpeedSubscriptionStatus> [Send]
            cancelLaneSubscription <CancelLaneSubscriptionStatus> [Send] 
          onTrack <OnTrackStatus> [Send]
          battery/
            charging <ChargingStatus> [Send]
            level <LevelStatus> [Send]
          version <VersionStatus> [Send]
        E/ 
          connection <ConnectionEvent>... [Send]
          rssi <RssiEvent>... [Send]
          offset <OffsetEvent>... [Send]
          lineDrift <LineDriftEvent>... [Send]
          hillCounter <HillCounterEvent>... [Send]
          wheelDistance <WheelDistanceEvent>... [Send]
          track <TrackEvent>... [Send]
          speed <SpeedEvent>... [Send]
          laneChanged <LaneChangedEvent>... [Send]
```

## Messages

### \<Host\>
The host's service provides the the discovering of vehicles.

#### \<HostIntent\>
```yaml
- type: discover
  payload:
    value: {true|false} | false
  
- type: discoverSubscription
  payload:
    topic: {topic-filter} | null
    subscribe: {true|false} | false
```

#### \<OnlineStatus\>, \<DiscoverIntentStatus\>
```yaml
value: {true|false}
```

#### \<DiscoverStatus\>, \<ScanningEvent\>
```yaml
timestamp: {nanos}
value: {true|false}
```
#### \<VehicleDiscoveredEvent\>
```yaml
timestamp: {nanos}
value:
  model: {model-name}
  rssi: {-127...0}
```

#### \<DiscoverSubscriptionIntentStatus\>
```yaml
timestamp: {nanos}
value:
  topic: {topic-filter}
  subscribe: {true|false}
```

#### \<DiscoverSubscriptionStatus\>
```yaml
timestamp: {nanos}
value: {topic-filter}...
```

### Vehicles
The vehicle's service provides the the management of vehicles.

This comprises... 
* ...actions: speed, lane-change, lights
* ...feedback: RSSI, track-location, power (and excess power), wheel distance (and drift), battery,



#### \<VehiclesIntent\>
```yaml
- type: connect
  payload:
    value: {true|false} | false

- type: speed
  payload:
    velocity: {-100...1000} | 0
    acceleration: {0...2000} | 0

- type: lane
  payload:
    velocity: {0...1000} | 0
    acceleration: {0...1000} | 0
    offset: {-100.0...100.0} | 0.0
    offsetFromCenter: {-100.0...100.0} | 0.0

- type: cancelLane
  payload:
    value: {true|false} | false


- type: lights
  payload:
    frontGreen:
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15} | 0
      frequency: {0...255} | 0
    
    frontRed: 
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15} | 0
      frequency: {0...255} | 0
    
    tail: 
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15} | 0
      frequency: {0...255} | 0
    
    engineRed: 
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15} | 0
      frequency: {0...255} | 0
    
    engineGreen: 
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15} | 0
      frequency: {0...255} | 0
    
    engineBlue: 
      effect: {off|steady|fade|pulse|flash|strobe} | off
      start: {0...15} | 0
      end: {0...15}  | 0
      frequency: {0...255} | 0

- type: connectSubscription
  payload:
    topic: {topic-filter} | null
    subscribe: {true|false} | false
    
- type: speedSubscription
  payload:
    topic: {topic-filter} | null
    subscribe: {true|false} | false

- type: laneSubscription
  payload:
    topic: {topic-filter} | null
    subscribe: {true|false} | false

- type: cancelLaneSubscription
  payload:
    topic: {topic-filter} |null
    subscribe: {true|false} | false

- type: lightsSubscription
  payload:
    topic: {topic-filter} | null
    subscribe: {true|false} | false

```

#### \<OnlineStatus\>, \<ConnectIntentStatus\>
```yaml
value: {true|false}
```

#### \<ChargingStatus\>, \<OnTrackStatus\>, \<ConnectionEvent\>
```yaml
timestamp: {nanos}
value: {true|false}
```

#### \<LevelStatus\>
```yaml
timestamp: {nanos}
value: {80...100}
```

#### \<VersionStatus\>
```yaml
timestamp: {nanos}
value: {Version-String}
```

#### \<RssiEvent\>
```yaml
timestamp: {nanos}
value: {0|Infinity}
```

#### \<LineDriftEvent\>
```yaml
timestamp: {nanos}
value: {0...255}
```

#### \<HillCounterEvent\>
```yaml
timestamp: {nanos}
value: 
  up: {0...255}
  down:{0...255}
```

#### \<WheelDistanceEvent\>
```yaml
timestamp: {nanos}
value:
  left: {0...255}
  right: {0...255}
```

#### \<TrackEvent\>
```yaml
timestamp: {nanos}
value:
  trackID: {0...127}
  trackLocation: {0...127}
  direction: {left|right}
```

#### \<SpeedEvent\>
```yaml
timestamp: {nanos}
value: {-100...1000}
```

#### \<LaneChangedEvent\>
```yaml
timestamp: {nanos}
value: {-100.0...100.0}
```

#### \<OffsetEvent\>
```yaml
timestamp: {nanos}
value: {Version-String}
```

#### \<VehicleDiscoveredEvent\>
```yaml
timestamp: {nanos}
model: {modelName}
rssi: {-127...0}
```

#### \<LightsIntentStatus\>
```yaml
timestamp: {nanos}
value:
  frontRed: {<LightEffect> | null}
  frontGreen: {<LightEffect> | null}
  tail: {<LightEffect> | null}
  engineRed: {<LightEffect> | null}
  engineGreen: {<LightEffect> | null}
  engineBlue: {<LightEffect> | null}
```

##### \<LightEffect\>
```yaml
effect: {off|steady|fade|pulse|flash|strobe}
start: {0...15}
end: {0...15}
frequency: {0...255}
```

#### \<SpeedIntentStatus\>
```yaml
timestamp: {nanos}
value:
  velocity: {-100...1000}
  acceleration: {0...2000}
```

#### \<LaneIntentStatus\>
```yaml
timestamp: {nanos}
value:
  velocity: {0...1000}
  acceleration: {0...2000}
  offsetFromCenter: {-100...100}
  offset: {-100...100}
```

#### \<CancelLaneIntentStatus\>
```yaml
timestamp: {nanos}
value: {true|false}
```

#### \<StatusStatus\>
```yaml
timestamp: {nanos}
value: {connected | disconnected | lost}
```

#### \<{Connect|Speed|Lane|CancelLane|Lights}SubscriptionIntentStatus\>
```yaml
timestamp: {nanos}
value:
  topic: {topic-filter}
  subscribe: {true|false}
```

#### \<{Connect|Speed|Lane|CancelLane|Lights}SubscriptionStatus\>
```yaml
timestamp: {nanos}
value: {topic-filter}...
```
---

### Example using the RemoteControl
Here, a 'RemoteControl' has been programmed using its own topics but respecting the hyperdrive messages.

In order to combine the two services, dynamic subsrciptions are used:

```
Anki/Hosts/U/I

- type: discoverSubscription
  payload:
    topic: RemoteControl/+/E/hosts/discover
    subscribe: true
``` 
 
 
 
```
Anki/Vehicles/U/I

- type: connectSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/connect/#
    subscribe: true

- type: lightsSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/lights/#
    subscribe: true
 

- type: laneSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/laneChange/#
    subscribe: true
 
 
- type: speedSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/speed/#
    subscribe: true
 
 
- type: speedSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/panic/#
    subscribe: true


- type: lightsSubscription
  payload:
    topic: RemoteControl/+/E/vehicles/panic/#
    subscribe: true
```
---

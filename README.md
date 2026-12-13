How to run code:

- Build

mvn clean package dependency:copy-dependencies

- Manual

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" Orchestrator DDF65009

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DiscoverOn rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" ConnectCar DDF65009 rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" TailStrobeOn DDF65009 rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" TailStrobeOff DDF65009 rc1

- GUI

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" Orchestrator

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" RemoteControlGui

- AutoPilot

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" Orchestrator

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" AutoPilotCar

- PitStop

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" Orchestrator

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" PitStopCar

MQTT Explorer Publish Panel

Trigger Vehicle Discovery:
- Topic: Anki/Hosts/U/hyperdrive/I/explorer
- Message:
{
  "type": "discover",
  "payload": {
    "value": true
  }
}

Connect to Vehicle DDF65009:
- Topic: Anki/Vehicles/U/DDF65009/I/explorer
- Message:
{
  "type": "connect",
  "payload": {
    "value": true
  }
}

Flash Tail Lights:
- Topic: Anki/Vehicles/U/DDF65009/I/explorer
- Message:
{
  "type": "lights",
  "payload": {
    "tail": {
      "effect": "strobe",
      "start": 15,
      "end": 0,
      "frequency": 100
    }
  }
}


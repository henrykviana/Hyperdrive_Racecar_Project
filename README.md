How to run code:

- Build

mvn clean package dependency:copy-dependencies

- Manual

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" WireRemoteControl DDF65009

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DiscoverOn rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" ConnectCar DDF65009 rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" TailStrobeOn DDF65009 rc1

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" TailStrobeOff DDF65009 rc1

- GUI

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" WireRemoteControl

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" RemoteControlGui

- AutoPilot

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" WireRemoteControl

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" AutoPilotCar

- PitStop

(separate Terminal)
MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" DynamicBridge

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" WireRemoteControl

MSYS_NO_PATHCONV=1 java -Dmqtt.broker=tcp://10.42.0.1:1883 -cp "target/classes;target/dependency/*" PitStopCar
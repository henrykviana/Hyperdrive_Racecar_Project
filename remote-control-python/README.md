# Python Hyperdrive Remote Control

This standalone MQTT 5 example wires the `DDF65009` vehicle to a
`RemoteControl` event stream, waits for Hyperdrive to confirm both dynamic
subscriptions, then publishes a connect event followed by a tail strobe event.
It does not replace or modify the Java program.

Run this while connected to the Anki/Hyperdrive network, with the MQTT broker
reachable at `10.42.0.1:1883`:

```powershell
python -m pip install -r requirements.txt
python remote_control.py
```

Install Python 3 with `pip` first if those commands are unavailable.

Optional arguments:

```powershell
python remote_control.py --host 10.42.0.1 --port 1883 --rc-id rc1 --vehicle-id DDF65009
```

The program configures these intents on the vehicle inbox:

- `connectSubscription` for `RemoteControl/U/rc1/E/vehicles/connect/#`
- `lightsSubscription` for `RemoteControl/U/rc1/E/vehicles/lights/#`

It waits for matching filters on the vehicle's `S/DIT` status topics before
sending commands. If it times out, check the broker address, vehicle ID, and
whether Hyperdrive is publishing subscription status to the API's documented
`Anki/Vehicles/U/{vehicleID}/S/DIT/...` topics. Stop the car safely before
testing on a track.

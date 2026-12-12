import argparse
import json
import sys
import threading
import time
import uuid

import paho.mqtt.client as mqtt


def strings_in(value):
    if isinstance(value, str):
        yield value
    elif isinstance(value, dict):
        for nested in value.values():
            yield from strings_in(nested)
    elif isinstance(value, list):
        for nested in value:
            yield from strings_in(nested)


class RemoteControl:
    def __init__(self, host, port, rc_id, vehicle_id, timeout):
        self.host = host
        self.port = port
        self.rc_id = rc_id
        self.vehicle_id = vehicle_id
        self.timeout = timeout
        self.event_prefix = f"RemoteControl/U/{rc_id}/E/vehicles"
        self.vehicle_intent = f"Anki/Vehicles/U/{vehicle_id}/I/python-remote-control"
        self.subscription_filters = {
            "connectSubscription": f"{self.event_prefix}/connect/#",
            "lightsSubscription": f"{self.event_prefix}/lights/#",
        }
        self.ready = threading.Event()
        self.condition = threading.Condition()
        self.acknowledged = set()
        self.subscription_mids = set()
        self.subscription_acks = set()
        self.subscription_failures = set()

        self.client = mqtt.Client(
            callback_api_version=mqtt.CallbackAPIVersion.VERSION2,
            client_id=f"python-rc-{rc_id}-{vehicle_id}-{uuid.uuid4().hex[:8]}",
            protocol=mqtt.MQTTv5,
        )
        self.client.on_connect = self.on_connect
        self.client.on_disconnect = self.on_disconnect
        self.client.on_message = self.on_message
        self.client.on_subscribe = self.on_subscribe

    def on_connect(self, client, userdata, flags, reason_code, properties):
        if reason_code.is_failure:
            print(f"MQTT connection failed: {reason_code}", file=sys.stderr)
            return
        print(f"Connected to MQTT broker at {self.host}:{self.port}")
        self.ready.set()

    def on_disconnect(self, client, userdata, disconnect_flags, reason_code, properties):
        if reason_code.is_failure:
            print(f"MQTT disconnected unexpectedly: {reason_code}", file=sys.stderr)

    def on_message(self, client, userdata, message):
        payload = message.payload.decode("utf-8", errors="replace")
        print(f"[RECV] {message.topic} => {payload}")
        for subscription_type, topic_filter in self.subscription_filters.items():
            expected_topic = (
                f"Anki/Vehicles/U/{self.vehicle_id}/S/DIT/{subscription_type}"
            )
            if message.topic != expected_topic:
                continue
            try:
                status = json.loads(payload)
            except json.JSONDecodeError:
                continue
            if topic_filter in strings_in(status):
                with self.condition:
                    self.acknowledged.add(subscription_type)
                    self.condition.notify_all()

    def on_subscribe(self, client, userdata, mid, reason_code_list, properties):
        if any(reason_code.is_failure for reason_code in reason_code_list):
            with self.condition:
                self.subscription_failures.add(mid)
                self.subscription_acks.add(mid)
                self.condition.notify_all()
            print(f"Broker rejected subscription request {mid}", file=sys.stderr)
            return
        with self.condition:
            self.subscription_acks.add(mid)
            self.condition.notify_all()

    def publish_json(self, topic, message):
        info = self.client.publish(
            topic,
            json.dumps(message, separators=(",", ":")),
            qos=1,
            retain=False,
        )
        if info.rc != mqtt.MQTT_ERR_SUCCESS:
            raise RuntimeError(f"Could not publish to {topic}: MQTT error {info.rc}")
        info.wait_for_publish(timeout=self.timeout)
        if not info.is_published():
            raise TimeoutError(f"Timed out publishing to {topic}")
        print(f"[PUB] {topic} => {json.dumps(message)}")

    def configure_subscriptions(self):
        for subscription_type, topic_filter in self.subscription_filters.items():
            status_topic = (
                f"Anki/Vehicles/U/{self.vehicle_id}/S/DIT/{subscription_type}"
            )
            result, mid = self.client.subscribe(status_topic, qos=1)
            if result != mqtt.MQTT_ERR_SUCCESS:
                raise RuntimeError(f"Could not subscribe to {status_topic}: {result}")
            self.subscription_mids.add(mid)

        deadline = time.monotonic() + self.timeout
        with self.condition:
            while not self.subscription_mids.issubset(self.subscription_acks):
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise TimeoutError("Timed out subscribing to Hyperdrive status topics")
                self.condition.wait(remaining)
            if self.subscription_failures:
                raise RuntimeError("Broker rejected a Hyperdrive status subscription")

        for subscription_type, topic_filter in self.subscription_filters.items():
            self.publish_json(
                self.vehicle_intent,
                {
                    "type": subscription_type,
                    "payload": {"topic": topic_filter, "subscribe": True},
                },
            )

        deadline = time.monotonic() + self.timeout
        with self.condition:
            while len(self.acknowledged) < len(self.subscription_filters):
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    missing = set(self.subscription_filters) - self.acknowledged
                    raise TimeoutError(
                        "Hyperdrive did not confirm these subscriptions: "
                        + ", ".join(sorted(missing))
                    )
                self.condition.wait(remaining)
        print("Hyperdrive confirmed connect and lights event subscriptions.")

    def connect_and_strobe(self):
        connect_topic = f"{self.event_prefix}/connect/{self.vehicle_id}"
        lights_topic = f"{self.event_prefix}/lights/{self.vehicle_id}"
        self.publish_json(
            connect_topic,
            {"type": "connect", "payload": {"value": True}},
        )
        time.sleep(1)
        self.publish_json(
            lights_topic,
            {
                "type": "lights",
                "payload": {
                    "tail": {
                        "effect": "strobe",
                        "start": 15,
                        "end": 0,
                        "frequency": 100,
                    }
                },
            },
        )

    def run(self):
        self.client.connect(self.host, self.port, keepalive=60)
        self.client.loop_start()
        try:
            if not self.ready.wait(self.timeout):
                raise TimeoutError("Timed out connecting to the MQTT broker")
            self.configure_subscriptions()
            self.connect_and_strobe()
        finally:
            self.client.disconnect()
            self.client.loop_stop()


def parse_args():
    parser = argparse.ArgumentParser(
        description="Connect a Hyperdrive vehicle and strobe its tail lights."
    )
    parser.add_argument("--host", default="10.42.0.1", help="MQTT broker host")
    parser.add_argument("--port", type=int, default=1883, help="MQTT broker port")
    parser.add_argument("--rc-id", default="rc1", help="RemoteControl unit ID")
    parser.add_argument("--vehicle-id", default="DDF65009", help="Hyperdrive vehicle ID")
    parser.add_argument(
        "--timeout",
        type=float,
        default=15,
        help="Seconds to wait for broker and subscription confirmations",
    )
    return parser.parse_args()


if __name__ == "__main__":
    args = parse_args()
    try:
        RemoteControl(
            args.host,
            args.port,
            args.rc_id,
            args.vehicle_id,
            args.timeout,
        ).run()
    except Exception as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)

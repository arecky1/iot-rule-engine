import json
import random
import time
from datetime import datetime
import paho.mqtt.client as mqtt

BROKER = "localhost"
PORT = 1883
TOPIC_TEMPERATURE = "sensors/temperature"
TOPIC_HUMIDITY = "sensors/humidity"
TOPIC_MOTION = "sensors/motion"
TOPIC_LIGHT ="sensors/light"

state = {
    "temperature": 20.0,
    "humidity": 50.0,
    "light": 1500.0
}

def generate_temperature():
    state["temperature"] += random.uniform(-0.5, 0.5)
    state["temperature"] = max(15.0, min(30.0, state["temperature"]))
    state["temperature"] = round(state["temperature"], 2)
    return state["temperature"]

def generate_humidity():
    state["humidity"] += random.uniform(-1.0, 1.0)
    state["humidity"] = max(30.0, min(80.0, state["humidity"]))
    state["humidity"] = round(state["humidity"], 2)
    return state["humidity"]

def generate_light():
    state["light"] += random.uniform(-50.0, 50.0)
    state["light"] = max(0.0, min(10000.0, state["light"]))
    state["light"] = round(state["light"], 1)
    return state["light"]

def generate_motion():
    return 1.0 if random.random() < 0.2 else 0.0

def build_message(sensor_id, sensor_type, value):
    return json.dumps({
        "sensorId": sensor_id,
        "type": sensor_type,
        "value": value,
        "timestamp": datetime.now().isoformat()
    })

def main():
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.connect(BROKER, PORT)
    client.loop_start()

    print("Simulator started. Publishing data...")

    while True:
        temp = generate_temperature()
        humidity = generate_humidity()
        motion = generate_motion()
        light = generate_light()

        client.publish(TOPIC_TEMPERATURE, build_message("temp-living-room-01", "TEMPERATURE", temp))
        print(f"[TEMPERATURE] temp-living-room-01: {temp}°C")

        client.publish(TOPIC_HUMIDITY, build_message("humidity-living-room-01", "HUMIDITY", humidity))
        print(f"[HUMIDITY]    humidity-living-room-01: {humidity}%")

        client.publish(TOPIC_MOTION, build_message("motion-hallway-01", "MOTION", motion))
        print(f"[MOTION]      motion-hallway-01: {motion}")

        client.publish(TOPIC_LIGHT, build_message("light-living-room-01", "LIGHT", light))
        print(f"[LIGHT]      light-living-room-01: {light}")

        print("---")
        time.sleep(1)

if __name__ == "__main__":
    main()
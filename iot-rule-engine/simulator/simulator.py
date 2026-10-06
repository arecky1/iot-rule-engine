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

state = {
    "temperature": 20.0,
    "humidity": 50.0,
}

def generate_temperature():
    state["temperature"] += random.uniform(-0.5, 0.5)
    state["temperature"] = round(state["temperature"], 2)
    return state["temperature"]

def generate_humidity():
    state["humidity"] += random.uniform(-1.0, 1.0)
    state["humidity"] = max(30.0, min(80.0, state["humidity"]))
    state["humidity"] = round(state["humidity"], 2)
    return state["humidity"]

def generate_motion():
    return random.random() < 0.2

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

    print("Symulator uruchomiony. Publikowanie danych...")

    while True:
        temp = generate_temperature()
        humidity = generate_humidity()
        motion = generate_motion()

        client.publish(TOPIC_TEMPERATURE, build_message("temp-salon-01", "TEMPERATURE", temp))
        print(f"[TEMPERATURE] temp-salon-01: {temp}°C")

        client.publish(TOPIC_HUMIDITY, build_message("humidity-salon-01", "HUMIDITY", humidity))
        print(f"[HUMIDITY]    humidity-salon-01: {humidity}%")

        client.publish(TOPIC_MOTION, build_message("motion-przedpokój-01", "MOTION", motion))
        print(f"[MOTION]      motion-przedpokój-01: {motion}")

        print("---")
        time.sleep(2)

if __name__ == "__main__":
    main()
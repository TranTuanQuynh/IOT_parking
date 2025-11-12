#define BLYNK_TEMPLATE_ID "TMPL63l295mI-"
#define BLYNK_TEMPLATE_NAME "Smart Parking"
#define BLYNK_AUTH_TOKEN "bmYkwU1xXKbL4BgwDR3mNt-dzsq_65Hg"

#include <WiFi.h>
#include <PubSubClient.h>
#include <ESP32Servo.h>
#include <BlynkSimpleEsp32.h>
#include <ArduinoJson.h>

// ==== WiFi ====
const char* ssid = "501";
const char* password = "244466666";

// ==== MQTT ====
const char* mqtt_server = "192.168.0.8";
const int mqtt_port = 1883;
const char* mqtt_client_id = "ESP32S3_GATE";
const char* topic_gate_command = "parking/gate/command";
const char* topic_status = "parking/status";

WiFiClient espClient;
PubSubClient client(espClient);

// ==== CHÂN PHẦN CỨNG ====
#define SERVO_ENTER 5
#define SERVO_EXIT 6
#define BUTTON_ENTER 18
#define BUTTON_EXIT 19
#define LED_GREEN 15
#define LED_RED   16
#define BUZZER    17

// ==== IR SENSOR ====
#define IR_SENSOR 20        // Chân cảm biến IR
#define IR_LED    21        // LED báo hiệu có vật cản

Servo servoEnter;
Servo servoExit;

// ==== TRẠNG THÁI ====
bool gateEnterOpen = false;
bool gateExitOpen = false;
unsigned long gateEnterOpenTime = 0;
unsigned long gateExitOpenTime = 0;
const unsigned long GATE_AUTO_CLOSE_MS = 5000;

bool lastEnterBtn = HIGH;
bool lastExitBtn = HIGH;

// Trạng thái cảm biến IR
bool lastIRState = HIGH;

// ==== HÀM MỞ/ĐÓNG ====
void openGateEnter() {
  if (gateEnterOpen) return;
  Serial.println("🚪 MỞ CỔNG VÀO");
  servoEnter.write(90);
  digitalWrite(LED_GREEN, HIGH);
  digitalWrite(BUZZER, HIGH); delay(150); digitalWrite(BUZZER, LOW);
  gateEnterOpen = true;
  gateEnterOpenTime = millis();
  Blynk.virtualWrite(V5, 1);
  client.publish(topic_status, "Gate Enter: OPEN");
}

void closeGateEnter() {
  if (!gateEnterOpen) return;
  Serial.println("🚪 ĐÓNG CỔNG VÀO");
  servoEnter.write(0);
  digitalWrite(LED_GREEN, LOW);
  gateEnterOpen = false;
  Blynk.virtualWrite(V5, 0);
  client.publish(topic_status, "Gate Enter: CLOSED");
}

void openGateExit() {
  if (gateExitOpen) return;
  Serial.println("🚪 MỞ CỔNG RA");
  servoExit.write(90);
  digitalWrite(LED_RED, HIGH);
  digitalWrite(BUZZER, HIGH); delay(150); digitalWrite(BUZZER, LOW);
  gateExitOpen = true;
  gateExitOpenTime = millis();
  Blynk.virtualWrite(V6, 1);
  client.publish(topic_status, "Gate Exit: OPEN");
}

void closeGateExit() {
  if (!gateExitOpen) return;
  Serial.println("🚪 ĐÓNG CỔNG RA");
  servoExit.write(0);
  digitalWrite(LED_RED, LOW);
  gateExitOpen = false;
  Blynk.virtualWrite(V6, 0);
  client.publish(topic_status, "Gate Exit: CLOSED");
}

// ==== MQTT CALLBACK ====
void callback(char* topic, byte* payload, unsigned int length) {
  StaticJsonDocument<128> doc;
  DeserializationError error = deserializeJson(doc, payload, length);
  if (error) return;

  const char* action = doc["action"];
  const char* gate = doc["gate"];

  if (strcmp(action, "open") == 0 && strcmp(gate, "enter") == 0) openGateEnter();
  else if (strcmp(action, "open") == 0 && strcmp(gate, "exit") == 0) openGateExit();
  else if (strcmp(action, "close") == 0 && strcmp(gate, "enter") == 0) closeGateEnter();
  else if (strcmp(action, "close") == 0 && strcmp(gate, "exit") == 0) closeGateExit();
}

// ==== BLYNK CALLBACK ====
BLYNK_WRITE(V5) {
  int state = param.asInt();
  if (state == 1 && !gateEnterOpen) openGateEnter();
}
BLYNK_WRITE(V6) {
  int state = param.asInt();
  if (state == 1 && !gateExitOpen) openGateExit();
}

// ==== WIFI ====
void setup_wifi() {
  WiFi.begin(ssid, password);
  Serial.print("📶 Connecting WiFi");
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  Serial.printf("\n✅ WiFi connected! IP: %s\n", WiFi.localIP().toString().c_str());
}

// ==== MQTT RECONNECT ====
void reconnectMQTT() {
  while (!client.connected()) {
    Serial.print("🔄 MQTT...");
    if (client.connect(mqtt_client_id)) {
      Serial.println("✅ Connected");
      client.subscribe(topic_gate_command);
      client.publish(topic_status, "ESP32 GATE ONLINE");
    } else {
      Serial.println("❌ Retry in 3s");
      delay(3000);
    }
  }
}

// ==== SETUP ====
void setup() {
  Serial.begin(115200);
  pinMode(BUTTON_ENTER, INPUT_PULLUP);
  pinMode(BUTTON_EXIT, INPUT_PULLUP);
  pinMode(LED_GREEN, OUTPUT);
  pinMode(LED_RED, OUTPUT);
  pinMode(BUZZER, OUTPUT);
  
  // Khởi tạo IR sensor và LED
  pinMode(IR_SENSOR, INPUT);
  pinMode(IR_LED, OUTPUT);
  digitalWrite(IR_LED, LOW);
  
  servoEnter.attach(SERVO_ENTER);
  servoExit.attach(SERVO_EXIT);
  servoEnter.write(0);
  servoExit.write(0);
  setup_wifi();
  Blynk.begin(BLYNK_AUTH_TOKEN, ssid, password);
  client.setServer(mqtt_server, mqtt_port);
  client.setCallback(callback);
  reconnectMQTT();
  Serial.println("✅ SYSTEM READY");
}

// ==== LOOP ====
void loop() {
  Blynk.run();
  if (!client.connected()) reconnectMQTT();
  client.loop();

  unsigned long now = millis();

  // TỰ ĐÓNG SAU 5 GIÂY
  if (gateEnterOpen && now - gateEnterOpenTime > GATE_AUTO_CLOSE_MS) closeGateEnter();
  if (gateExitOpen && now - gateExitOpenTime > GATE_AUTO_CLOSE_MS) closeGateExit();

  // NÚT NHẤN VẬT LÝ (DEBOUNCE)
  bool enterBtn = digitalRead(BUTTON_ENTER);
  bool exitBtn = digitalRead(BUTTON_EXIT);

  if (enterBtn == LOW && lastEnterBtn == HIGH && !gateEnterOpen) openGateEnter();
  if (exitBtn == LOW && lastExitBtn == HIGH && !gateExitOpen) openGateExit();

  lastEnterBtn = enterBtn;
  lastExitBtn = exitBtn;

  // ==== XỬ LÝ CẢM BIẾN IR ====
  bool irState = digitalRead(IR_SENSOR);
  
  // Khi phát hiện vật cản (IR_SENSOR = LOW)
  if (irState == LOW && lastIRState == HIGH) {
    digitalWrite(IR_LED, HIGH);  // Bật LED
    Serial.println("⚠️ Phát hiện vật cản!");
    client.publish(topic_status, "IR: Obstacle detected");
    Blynk.virtualWrite(V7, 1);  // Gửi trạng thái lên Blynk 
  }
  // Khi không còn vật cản (IR_SENSOR = HIGH)
  else if (irState == HIGH && lastIRState == LOW) {
    digitalWrite(IR_LED, LOW);   // Tắt LED
    Serial.println("✅ Không còn vật cản");
    client.publish(topic_status, "IR: Clear");
    Blynk.virtualWrite(V7, 0);
  }
  
  lastIRState = irState;

  delay(50);
}
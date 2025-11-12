#include "esp_camera.h"
#include <WiFi.h>
#include "esp_http_server.h"
#include <SPI.h>
#include <MFRC522.h>
#include <PubSubClient.h>
#include <time.h>

// ==== WiFi ====
const char* ssid = "501";
const char* password = "244466666";

// ==== MQTT ====
const char* mqtt_server = "192.168.0.8";
const int mqtt_port = 1883;
const char* mqtt_topic_detection = "parking/detection"; // Topic gửi Python
const char* mqtt_topic_status = "esp32s3/status";

WiFiClient espClient;
PubSubClient client(espClient);

// ==== RFID RC522 ====
#define SS_PIN   14
#define RST_PIN  45
#define SCK_PIN  21
#define MOSI_PIN 47
#define MISO_PIN 48
MFRC522 rfid(SS_PIN, RST_PIN);

// ==== HC-SR04 (x2) ====
#define ENTER_TRIG 41  // Cổng VÀO - TRIG
#define ENTER_ECHO 42  // Cổng VÀO - ECHO
#define EXIT_TRIG  39  // Cổng RA - TRIG
#define EXIT_ECHO  38  // Cổng RA - ECHO

// ==== Camera pins (OV2640) ====
#define PWDN_GPIO_NUM     4
#define RESET_GPIO_NUM    10
#define XCLK_GPIO_NUM     40
#define SIOD_GPIO_NUM     17
#define SIOC_GPIO_NUM     18
#define Y9_GPIO_NUM        8
#define Y8_GPIO_NUM        6
#define Y7_GPIO_NUM        3
#define Y6_GPIO_NUM        7
#define Y5_GPIO_NUM       46
#define Y4_GPIO_NUM       15
#define Y3_GPIO_NUM        9
#define Y2_GPIO_NUM       16
#define VSYNC_GPIO_NUM    12
#define HREF_GPIO_NUM     11
#define PCLK_GPIO_NUM      5

#define STATUS_LED 13

httpd_handle_t stream_httpd = NULL;

// ==== RFID ====
String lastUID = "";
unsigned long lastUIDMillis = 0;
const unsigned long UID_DEBOUNCE_MS = 5000; 

// ==== Trạng thái cảm biến ====
bool carAtEnter = false;
bool carAtExit = false;
unsigned long lastEnterDetection = 0;
unsigned long lastExitDetection = 0;
const unsigned long SENSOR_COOLDOWN = 3000; // 3s cooldown 

// ==== NTP ====
const char* ntpServer = "pool.ntp.org";
const long gmtOffset_sec = 7 * 3600; // UTC+7
const int daylightOffset_sec = 0;

// ==== HÀM ĐO KHOẢNG CÁCH HC-SR04 ====
long measureDistance(int trigPin, int echoPin) {
  digitalWrite(trigPin, LOW);
  delayMicroseconds(2);
  digitalWrite(trigPin, HIGH);
  delayMicroseconds(10);
  digitalWrite(trigPin, LOW);
  
  long duration = pulseIn(echoPin, HIGH, 30000); // Timeout 30ms
  if (duration == 0) return -1; // Không có phản hồi
  
  long distance = duration * 0.034 / 2; // cm
  return distance;
}

// ==== KIỂM TRA CÓ XE ====
bool isCarPresent(int trigPin, int echoPin) {
  long dist = measureDistance(trigPin, echoPin);
  if (dist == -1) return false; // Lỗi đo

  // Xe ở trong vòng 10cm (10 cm)
  bool carDetected = (dist > 5 && dist < 10); // 5cm - 10cm
  
  if (carDetected) {
    Serial.printf("  📏 Khoảng cách: %ld cm\n", dist);
  }
  
  return carDetected;
}

// ==== HTTP CAPTURE HANDLER (Trả 1 ảnh JPEG) ====
static esp_err_t capture_handler(httpd_req_t *req) {
  camera_fb_t * fb = esp_camera_fb_get();
  if (!fb) {
    Serial.println("❌ Camera fb_get NULL");
    httpd_resp_send_500(req);
    return ESP_FAIL;
  }
  
  httpd_resp_set_type(req, "image/jpeg");
  httpd_resp_set_hdr(req, "Access-Control-Allow-Origin", "*");
  httpd_resp_set_hdr(req, "Content-Disposition", "inline; filename=capture.jpg");
  
  esp_err_t res = httpd_resp_send(req, (const char *)fb->buf, fb->len);
  esp_camera_fb_return(fb);
  
  Serial.printf("📸 Ảnh đã gửi (%d bytes)\n", fb->len);
  return res;
}

// ==== MJPEG STREAM HANDLER ====
static esp_err_t stream_handler(httpd_req_t *req) {
  camera_fb_t *fb = NULL;
  esp_err_t res = ESP_OK;
  char part_buf[64];
  
  static const char* _STREAM_CONTENT_TYPE = "multipart/x-mixed-replace;boundary=frame";
  static const char* _STREAM_BOUNDARY = "\r\n--frame\r\n";
  static const char* _STREAM_PART = "Content-Type: image/jpeg\r\nContent-Length: %u\r\n\r\n";

  res = httpd_resp_set_type(req, _STREAM_CONTENT_TYPE);
  if (res != ESP_OK) return res;

  while (true) {
    fb = esp_camera_fb_get();
    if (!fb) {
      Serial.println("❌ Stream frame failed");
      delay(100);
      continue;
    }
    
    size_t hlen = snprintf(part_buf, 64, _STREAM_PART, fb->len);
    res = httpd_resp_send_chunk(req, _STREAM_BOUNDARY, strlen(_STREAM_BOUNDARY));
    if (res == ESP_OK) res = httpd_resp_send_chunk(req, part_buf, hlen);
    if (res == ESP_OK) res = httpd_resp_send_chunk(req, (const char*)fb->buf, fb->len);
    if (res == ESP_OK) res = httpd_resp_send_chunk(req, "\r\n", 2);
    
    esp_camera_fb_return(fb);
    
    if (res != ESP_OK) break;
    delay(100); // ~10 fps
  }

  return res;
}

// ==== START HTTP SERVER ====
void startCameraServer() {
  httpd_config_t config = HTTPD_DEFAULT_CONFIG();
  config.server_port = 80;
  config.ctrl_port = 32768;

  httpd_uri_t stream_uri = {
    .uri = "/stream",
    .method = HTTP_GET,
    .handler = stream_handler,
    .user_ctx = NULL
  };
  
  httpd_uri_t capture_uri = {
    .uri = "/capture",
    .method = HTTP_GET,
    .handler = capture_handler,
    .user_ctx = NULL
  };

  if (httpd_start(&stream_httpd, &config) == ESP_OK) {
    httpd_register_uri_handler(stream_httpd, &stream_uri);
    httpd_register_uri_handler(stream_httpd, &capture_uri);
    Serial.println("✅ HTTP server started");
  } else {
    Serial.println("❌ HTTP server start failed!");
  }
}

// ==== WIFI RECONNECT ====
void ensureWiFi() {
  if (WiFi.status() == WL_CONNECTED) return;
  
  Serial.print("📶 Reconnecting WiFi...");
  WiFi.disconnect();
  WiFi.begin(ssid, password);
  
  unsigned long start = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - start < 15000) {
    Serial.print(".");
    delay(500);
  }
  
  if (WiFi.status() == WL_CONNECTED) {
    Serial.printf("\n✅ WiFi OK, IP: %s\n", WiFi.localIP().toString().c_str());
  } else {
    Serial.println("\n❌ WiFi failed!");
  }
}

// ==== MQTT RECONNECT ====
void reconnectMQTT() {
  int attempts = 0;
  while (!client.connected() && attempts < 3) {
    Serial.print("🔌 Connecting MQTT...");
    
    if (client.connect("ESP32S3_Camera")) {
      Serial.println("✅ MQTT OK");
      client.publish(mqtt_topic_status, "ESP32-Camera online");
      break;
    } else {
      Serial.printf("❌ MQTT failed (rc=%d)\n", client.state());
      attempts++;
      delay(3000);
      ensureWiFi();
    }
  }
}

// ==== GET ISO TIME ====
String getISOTime() {
  time_t now;
  struct tm timeinfo;
  time(&now);
  localtime_r(&now, &timeinfo);
  
  char buf[32];
  strftime(buf, sizeof(buf), "%Y-%m-%dT%H:%M:%S%z", &timeinfo);
  return String(buf);
}

// ==== LED BLINK ====
void blinkStatus(int times, int ms_delay = 120) {
  for (int i = 0; i < times; i++) {
    digitalWrite(STATUS_LED, HIGH);
    delay(ms_delay);
    digitalWrite(STATUS_LED, LOW);
    delay(ms_delay);
  }
}

// ==== GỬI DỮ LIỆU ĐẾN PYTHON ====
void sendDetectionData(String uid, String gate) {
  String ts = getISOTime();
  int rssi = WiFi.RSSI();
  String ip = WiFi.localIP().toString();
  String capture_url = "http://" + ip + "/capture";

  // JSON payload
  String payload = "{";
  payload += "\"uid\":\"" + uid + "\",";
  payload += "\"gate\":\"" + gate + "\",";
  payload += "\"capture_url\":\"" + capture_url + "\",";
  payload += "\"ip\":\"" + ip + "\",";
  payload += "\"timestamp\":\"" + ts + "\",";
  payload += "\"rssi\":" + String(rssi);
  payload += "}";

  if (client.connected()) {
    bool ok = client.publish(mqtt_topic_detection, payload.c_str());
    Serial.printf("📤 Published to Python: %s\n", payload.c_str());
    Serial.printf("   Status: %s\n", ok ? "✅ OK" : "❌ Failed");
  } else {
    Serial.println("❌ MQTT disconnected, cannot publish!");
    reconnectMQTT();
  }
}

// ==== SETUP ====
void setup() {
  Serial.begin(115200);
  delay(500);
  
  pinMode(STATUS_LED, OUTPUT);
  digitalWrite(STATUS_LED, LOW);

  // HC-SR04 setup
  pinMode(ENTER_TRIG, OUTPUT);
  pinMode(ENTER_ECHO, INPUT);
  pinMode(EXIT_TRIG, OUTPUT);
  pinMode(EXIT_ECHO, INPUT);

  Serial.println("\n" + String(60, '='));
  Serial.println("🚗 ESP32-S3: Camera + RFID + 2x HC-SR04");
  Serial.println(String(60, '='));

  // WiFi
  WiFi.mode(WIFI_STA);
  WiFi.begin(ssid, password);
  Serial.printf("📶 Connecting to %s", ssid);
  
  unsigned long start = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - start < 20000) {
    Serial.print(".");
    delay(500);
  }
  
  if (WiFi.status() == WL_CONNECTED) {
    Serial.printf("\n✅ WiFi connected!\n");
    Serial.printf("   IP: %s\n", WiFi.localIP().toString().c_str());
    Serial.printf("   RSSI: %d dBm\n", WiFi.RSSI());
    blinkStatus(2, 100);
  } else {
    Serial.println("\n❌ WiFi connection failed!");
  }

  // NTP
  configTime(gmtOffset_sec, daylightOffset_sec, ntpServer);
  Serial.println("⏱️  NTP sync started");

  // Camera init
  Serial.println("📷 Initializing camera...");
  camera_config_t config;
  config.ledc_channel = LEDC_CHANNEL_0;
  config.ledc_timer = LEDC_TIMER_0;
  config.pin_d0 = Y2_GPIO_NUM;
  config.pin_d1 = Y3_GPIO_NUM;
  config.pin_d2 = Y4_GPIO_NUM;
  config.pin_d3 = Y5_GPIO_NUM;
  config.pin_d4 = Y6_GPIO_NUM;
  config.pin_d5 = Y7_GPIO_NUM;
  config.pin_d6 = Y8_GPIO_NUM;
  config.pin_d7 = Y9_GPIO_NUM;
  config.pin_xclk = XCLK_GPIO_NUM;
  config.pin_pclk = PCLK_GPIO_NUM;
  config.pin_vsync = VSYNC_GPIO_NUM;
  config.pin_href = HREF_GPIO_NUM;
  config.pin_sccb_sda = SIOD_GPIO_NUM;
  config.pin_sccb_scl = SIOC_GPIO_NUM;
  config.pin_pwdn = PWDN_GPIO_NUM;
  config.pin_reset = RESET_GPIO_NUM;
  config.xclk_freq_hz = 20000000;
  config.pixel_format = PIXFORMAT_JPEG;
  config.grab_mode = CAMERA_GRAB_LATEST;

  if (psramFound()) {
    Serial.println("   ✅ PSRAM found");
    config.frame_size = FRAMESIZE_VGA; // 640x480
    config.jpeg_quality = 10;
    config.fb_count = 2;
  } else {
    Serial.println("   ⚠️  No PSRAM");
    config.frame_size = FRAMESIZE_QVGA; // 320x240
    config.jpeg_quality = 12;
    config.fb_count = 1;
  }

  esp_err_t err = esp_camera_init(&config);
  if (err != ESP_OK) {
    Serial.printf("❌ Camera init FAILED! Error: 0x%x\n", err);
    Serial.println("   Hãy kiểm tra kết nối camera!");
  } else {
    Serial.println("✅ Camera initialized");
    startCameraServer();
    Serial.printf("   🌐 Stream:  http://%s/stream\n", WiFi.localIP().toString().c_str());
    Serial.printf("   📸 Capture: http://%s/capture\n", WiFi.localIP().toString().c_str());
  }

  // RFID init
  Serial.println("💳 Initializing RFID RC522...");
  SPI.begin(SCK_PIN, MISO_PIN, MOSI_PIN, SS_PIN);
  rfid.PCD_Init();
  
  // Test RFID
  byte version = rfid.PCD_ReadRegister(rfid.VersionReg);
  if (version == 0x00 || version == 0xFF) {
    Serial.println("❌ RFID không phát hiện! Kiểm tra kết nối SPI!");
  } else {
    Serial.printf("✅ RFID OK (version: 0x%02X)\n", version);
  }

  // MQTT init
  Serial.println("🔌 Initializing MQTT...");
  client.setServer(mqtt_server, mqtt_port);
  client.setKeepAlive(60);
  reconnectMQTT();

  Serial.println("\n" + String(60, '='));
  Serial.println("✅ SYSTEM READY - Waiting for cars...");
  Serial.println(String(60, '=') + "\n");
}

// ==== LOOP ====
void loop() {
  // Ensure connections
  ensureWiFi();
  if (!client.connected()) reconnectMQTT();
  client.loop();

  unsigned long nowMs = millis();

  // ===== KIỂM TRA CẢM BIẾN CỔNG VÀO =====
  if ((nowMs - lastEnterDetection) > SENSOR_COOLDOWN) {
    bool carNow = isCarPresent(ENTER_TRIG, ENTER_ECHO);
    
    if (carNow && !carAtEnter) {
      carAtEnter = true;
      lastEnterDetection = nowMs;
      Serial.println("\n🚗 ========== XE Ở CỔNG VÀO ==========");
      Serial.println("   Đợi quẹt thẻ RFID...");
      blinkStatus(2, 100);
    } else if (!carNow && carAtEnter) {
      carAtEnter = false;
      Serial.println("   ↩️  Xe rời cổng VÀO\n");
    }
  }

  // ===== KIỂM TRA CẢM BIẾN CỔNG RA =====
  if ((nowMs - lastExitDetection) > SENSOR_COOLDOWN) {
    bool carNow = isCarPresent(EXIT_TRIG, EXIT_ECHO);
    
    if (carNow && !carAtExit) {
      carAtExit = true;
      lastExitDetection = nowMs;
      Serial.println("\n🚗 ========== XE Ở CỔNG RA ==========");
      Serial.println("   Đợi quẹt thẻ RFID...");
      blinkStatus(2, 100);
    } else if (!carNow && carAtExit) {
      carAtExit = false;
      Serial.println("   ↩️  Xe rời cổng RA\n");
    }
  }

  // ===== ĐỌC RFID KHI CÓ XE =====
  if ((carAtEnter || carAtExit)) {
    if (!rfid.PICC_IsNewCardPresent()) {
      delay(50);
      return;
    }
    
    if (!rfid.PICC_ReadCardSerial()) {
      delay(50);
      return;
    }

    // Build UID string
    String uidString = "";
    for (byte i = 0; i < rfid.uid.size; i++) {
      char buf[3];
      sprintf(buf, "%02X", rfid.uid.uidByte[i]);
      uidString += String(buf);
    }

    // Debounce
    if (uidString == lastUID && (nowMs - lastUIDMillis) < UID_DEBOUNCE_MS) {
      Serial.println("   ↩️  Duplicate UID, ignored");
      rfid.PICC_HaltA();
      rfid.PCD_StopCrypto1();
      delay(100);
      return;
    }

    lastUID = uidString;
    lastUIDMillis = nowMs;

    // Xác định cổng
    String gate = carAtEnter ? "enter" : "exit";
    
    Serial.println("\n💳 ========== RFID DETECTED ==========");
    Serial.printf("   UID:  %s\n", uidString.c_str());
    Serial.printf("   Gate: %s\n", gate.c_str());
    Serial.println("   Sending to Python AI...");
    
    // Gửi dữ liệu đến Python
    sendDetectionData(uidString, gate);
    
    Serial.println("======================================\n");
    
    blinkStatus(3, 80);

    // Cleanup RFID
    rfid.PICC_HaltA();
    rfid.PCD_StopCrypto1();
    
    delay(200);
  }

  delay(100);
}
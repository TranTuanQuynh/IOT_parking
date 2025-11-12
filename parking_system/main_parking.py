
import os
import cv2
from ultralytics import YOLO
from paddleocr import PaddleOCR
import gdown
import paho.mqtt.client as mqtt
import mysql.connector
import json
import requests
from datetime import datetime
import time 

# =========================
# CẤU HÌNH
# =========================
MQTT_BROKER = "192.168.0.8"  # IP broker MQTT
MQTT_PORT = 1883
MQTT_TOPIC_DETECTION = "parking/detection"
MQTT_TOPIC_COMMAND = "parking/gate/command"
DB_HOST = "localhost"
DB_USER = "root" 
DB_PASS = "" 
DB_NAME = "parking_db"  

yolo_weights = "license_plate_detector.pt"
ocr = PaddleOCR(lang='en', use_textline_orientation=True)

# Kết nối DB
try:
    db_conn = mysql.connector.connect(
        host=DB_HOST, user=DB_USER, password=DB_PASS, database=DB_NAME
    )
    cursor = db_conn.cursor()
    print("✅ DB connected")
except Exception as e:
    print(f"❌ DB error: {e}")
    exit(1)

# MQTT Client
client = mqtt.Client(callback_api_version=mqtt.CallbackAPIVersion.VERSION2)
client.connect(MQTT_BROKER, MQTT_PORT, 60)
client.subscribe(MQTT_TOPIC_DETECTION)

def download_image_with_retry(url, max_retries=3, timeout=30):
    """Tải ảnh với retry và timeout cao hơn"""
    for attempt in range(max_retries):
        try:
            print(f"   📥 Tải ảnh lần {attempt + 1}/{max_retries} (timeout={timeout}s)...")
            start_time = time.time()
            img_resp = requests.get(url, timeout=timeout)
            elapsed = time.time() - start_time
            print(f"   ⏱️  Tải xong trong {elapsed:.2f}s")
            
            if img_resp.status_code == 200:
                return img_resp
            else:
                print(f"   ❌ Status code: {img_resp.status_code}")
        except requests.exceptions.ReadTimeout:
            print(f"   ❌ Timeout lần {attempt + 1}")
        except Exception as e:
            print(f"   ❌ Lỗi tải: {e}")
        
        if attempt < max_retries - 1:
            print("   🔄 Retry sau 2s...")
            time.sleep(2)
    
    return None

def on_message(client, userdata, msg):
    try:
        payload = json.loads(msg.payload.decode())
        uid = payload['uid']
        gate = payload['gate']
        capture_url = payload['capture_url']
        
        print(f"Nhận: UID={uid}, Gate={gate}, URL={capture_url}")
        
        # Tải ảnh với retry
        img_resp = download_image_with_retry(capture_url, max_retries=3, timeout=30)
        if not img_resp or img_resp.status_code != 200:
            print("❌ Không tải được ảnh sau retry")
            return
        
        # Save ảnh
        temp_path = "temp_capture.jpg"
        with open(temp_path, "wb") as f:
            f.write(img_resp.content)
        print(f"✅ Ảnh lưu: {temp_path} ({len(img_resp.content)} bytes)")
        
        # Nhận dạng biển số
        plate = recognize_plate(temp_path)
        print(f"Biển số: {plate}")
        
        # Lưu/kiểm tra DB
        if gate == "enter":
            cursor.execute(
                "INSERT INTO vehicles (uid, plate, entry_time, status) VALUES (%s, %s, %s, 'active') "
                "ON DUPLICATE KEY UPDATE plate=%s, entry_time=%s, status='active'", 
                (uid, plate, datetime.now(), plate, datetime.now())
            )
            db_conn.commit()
            print("✅ Lưu DB: Vào bãi")
            open_gate("enter")
        elif gate == "exit":
            cursor.execute("UPDATE vehicles SET exit_time=%s, status='inactive' WHERE uid=%s", (datetime.now(), uid))
            db_conn.commit()
            if cursor.rowcount > 0:
                print("✅ Lưu DB: Ra bãi")
                open_gate("exit")
            else:
                print("⚠️ UID không tồn tại trong DB")
        
        # Xóa temp file
        if os.path.exists(temp_path):
            os.remove(temp_path)
    
    except json.JSONDecodeError as e:
        print(f"❌ Lỗi parse JSON: {e}")
    except Exception as e:
        print(f"❌ Lỗi trong on_message: {e}")
        # Không crash thread, tiếp tục

def detect_license_plate(image_path, yolo_model_path="license_plate_detector.pt"):
    if not os.path.exists(yolo_model_path):
        print(f"[⚠] Không tìm thấy mô hình '{yolo_model_path}', đang tải về...")
        gdown_url = "https://drive.google.com/uc?id=1Zmf5ynaTFhmln2z7Qvv-tgjkWQYQ9Zdw"
        gdown.download(gdown_url, yolo_model_path, quiet=False)
    model = YOLO(yolo_model_path)
    img = cv2.imread(image_path)
    if img is None:
        raise FileNotFoundError(f"Không tìm thấy ảnh: {image_path}")
    results = model(img)
    boxes = results[0].boxes.xyxy.cpu().numpy() if results and len(results[0].boxes) > 0 else []
    classes = results[0].boxes.cls.cpu().numpy() if results and len(results[0].boxes) > 0 else []
    print(f"[DEBUG] Số detections: {len(boxes)}, Classes: {classes}")
    if len(boxes) == 0:
        raise ValueError("Không phát hiện được biển số trong ảnh.")
    plate_boxes = []
    for i, cls in enumerate(classes):
        if int(cls) == 0:
            plate_boxes.append(boxes[i])
    if len(plate_boxes) == 0:
        plate_boxes = [boxes[0]]
    areas = [(x2 - x1) * (y2 - y1) for x1, y1, x2, y2 in plate_boxes]
    max_idx = areas.index(max(areas))
    x1, y1, x2, y2 = map(int, plate_boxes[max_idx])
    plate_crop = img[y1:y2, x1:x2]
    print(f"[DEBUG] Crop vùng: ({x1},{y1}) - ({x2},{y2}), Diện tích: {areas[max_idx]}")
    return img, plate_crop

def recognize_plate(image_path):
    print(f"🚗 Đang xử lý ảnh: {image_path}")
    original_img, plate_crop = detect_license_plate(image_path, yolo_model_path=yolo_weights)
    processed_path = "plate_crop.jpg"
    cv2.imwrite(processed_path, plate_crop)
    result = ocr.ocr(processed_path)
    print("\n🔍 Kết quả OCR thô:")
    print(result)
    texts = []
    confidences = []
    for item in result:
        if item is None:
            continue
        if isinstance(item, dict):
            if 'rec_texts' in item:
                texts.extend(item['rec_texts'])
                if 'rec_scores' in item:
                    confidences.extend(item['rec_scores'])
                print(f"[DEBUG] Dict format: texts={item.get('rec_texts', [])}")
        else:
            for line in item:
                if len(line) >= 2 and isinstance(line[1], (list, tuple)):
                    text = line[1][0]
                    conf = line[1][1]
                    if conf > 0.5:
                        texts.append(text)
                        confidences.append(conf)
                    print(f"[DEBUG] Standard: text='{text}', conf={conf}")
    if len(texts) == 0:
        return "Không nhận dạng được"
    plate_text = "".join(texts).replace(" ", "").upper()
    if len(plate_text) >= 7 and plate_text[3].isalpha():
        plate_text = plate_text[:3] + "-" + plate_text[3:]
    print(f"[DEBUG] Texts ghép: {plate_text}, Confidences: {confidences}")
    os.remove(processed_path)
    return plate_text

def open_gate(gate):
    payload = json.dumps({"action": "open", "gate": gate})
    client.publish(MQTT_TOPIC_COMMAND, payload)
    print(f"📤 Gửi lệnh mở {gate}")

# Chạy MQTT
client.on_message = on_message
client.loop_start()

print("Python MQTT listener started...")
try:
    input("Nhấn Enter để dừng...")
except KeyboardInterrupt:
    print("\nDừng script...")
finally:
    client.loop_stop()
    cursor.close()
    db_conn.close()
    print("✅ Cleanup OK")
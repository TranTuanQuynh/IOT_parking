import os
import cv2
from ultralytics import YOLO
from paddleocr import PaddleOCR
import gdown  # pip install gdown

# =========================
# CẤU HÌNH ĐƯỜNG DẪN
# =========================
image_path = "test_plate2.jpg"  # Ảnh cần nhận dạng (thay bằng test_plate2.jpg để test cũ)
yolo_weights = "license_plate_detector.pt"  # Model chuyên license plate

# =========================
# HÀM PHÁT HIỆN BIỂN SỐ (CẬP NHẬT CHO MODEL MỚI)
# =========================
def detect_license_plate(image_path, yolo_model_path="license_plate_detector.pt"):
    # Tự động download model nếu chưa có
    if not os.path.exists(yolo_model_path):
        print(f"[⚠] Không tìm thấy mô hình '{yolo_model_path}', đang tải về...")
        gdown_url = "https://drive.google.com/uc?id=1Zmf5ynaTFhmln2z7Qvv-tgjkWQYQ9Zdw"
        gdown.download(gdown_url, yolo_model_path, quiet=False)

    # Tải mô hình
    model = YOLO(yolo_model_path)

    # Đọc ảnh
    img = cv2.imread(image_path)
    if img is None:
        raise FileNotFoundError(f"Không tìm thấy ảnh: {image_path}")

    # Dự đoán (model detect 'license_plate')
    results = model(img)
    boxes = results[0].boxes.xyxy.cpu().numpy() if results and len(results[0].boxes) > 0 else []
    classes = results[0].boxes.cls.cpu().numpy() if results and len(results[0].boxes) > 0 else []

    print(f"[DEBUG] Số detections: {len(boxes)}, Classes: {classes}")  # Debug: In class IDs

    if len(boxes) == 0:
        raise ValueError("Không phát hiện được biển số trong ảnh.")

    # Filter chỉ license_plate (class 0 thường là 'license_plate' trong model này)
    plate_boxes = []
    for i, cls in enumerate(classes):
        if int(cls) == 0:  # Giả sử class 0 = license_plate (check debug output nếu khác)
            plate_boxes.append(boxes[i])

    if len(plate_boxes) == 0:
        # Fallback: Lấy box lớn nhất nếu không filter được
        plate_boxes = [boxes[0]]

    # Lấy box có diện tích lớn nhất
    areas = [(x2 - x1) * (y2 - y1) for x1, y1, x2, y2 in plate_boxes]
    max_idx = areas.index(max(areas))
    x1, y1, x2, y2 = map(int, plate_boxes[max_idx])
    plate_crop = img[y1:y2, x1:x2]

    print(f"[DEBUG] Crop vùng: ({x1},{y1}) - ({x2},{y2}), Diện tích: {areas[max_idx]}")

    return img, plate_crop


# =========================
# HÀM NHẬN DẠNG KÝ TỰ (GIỮ NGUYÊN FIX PARSING)
# =========================
def recognize_plate(image_path):
    print(f"🚗 Đang xử lý ảnh: {image_path}")

    # Phát hiện biển số
    original_img, plate_crop = detect_license_plate(image_path, yolo_model_path=yolo_weights)

    # Lưu tạm ảnh cắt (để check thủ công nếu cần)
    processed_path = "plate_crop.jpg"
    cv2.imwrite(processed_path, plate_crop)

    # Nhận dạng ký tự bằng PaddleOCR
    ocr = PaddleOCR(lang='en', use_textline_orientation=True)
    result = ocr.ocr(processed_path)

    print("\n🔍 Kết quả OCR thô:")
    print(result)

    # Trích xuất văn bản (Xử lý cả định dạng list-of-lists và list-of-dicts)
    texts = []
    confidences = []
    for item in result:
        if item is None:
            continue
        
        if isinstance(item, dict):
            # Định dạng dict
            if 'rec_texts' in item:
                texts.extend(item['rec_texts'])
                if 'rec_scores' in item:
                    confidences.extend(item['rec_scores'])
                print(f"[DEBUG] Dict format: texts={item.get('rec_texts', [])}")
        else:
            # Định dạng chuẩn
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

    # Ghép và làm sạch (cho biển VN: giữ -, loại space thừa, uppercase)
    plate_text = "".join(texts).replace(" ", "").upper()
    # Format lại nếu cần (ví dụ: insert - sau 3 ký tự đầu)
    if len(plate_text) >= 7 and plate_text[3].isalpha():
        plate_text = plate_text[:3] + "-" + plate_text[3:]

    print(f"[DEBUG] Texts ghép: {plate_text}, Confidences: {confidences}")
    return plate_text


# =========================
# CHẠY CHƯƠNG TRÌNH
# =========================
if __name__ == "__main__":
    try:
        plate_number = recognize_plate(image_path)
        print(f"\n✅ Biển số nhận dạng được: {plate_number}")
    except Exception as e:
        print(f"\n❌ Lỗi: {e}")
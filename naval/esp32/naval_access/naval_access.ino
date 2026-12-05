// Board: ESP32 Dev Module.  Library (Library Manager): "MFRC522" by GithubCommunity
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <HTTPClient.h>
#include <SPI.h>
#include <MFRC522.h>

// ===== EDIT THESE =====
const char* WIFI_NAME  = "YOUR_HOTSPOT_NAME";
const char* WIFI_PASS  = "YOUR_HOTSPOT_PASSWORD";
const char* RENDER_URL = "https://YOUR-SERVICE.onrender.com"; // your Render URL (no trailing slash)
const char* KEY        = "YOUR_ADMIN_KEY";                    // same as API_KEY in Render / config.properties
const char* ZONE       = "Zone%20A";

// ===== PINS (change to match your wiring) =====
#define SS_PIN    5    // RC522 SDA   (SCK=18, MISO=19, MOSI=23, VCC=3.3V)
#define RST_PIN   22
#define PIR_PIN   27
#define BUZZER    25   // active buzzer
#define GREEN_LED 26
#define RED_LED   33

const unsigned long WARMUP = 30000;   // PIR settling time
const unsigned long GRACE  = 8000;    // time to scan a card after motion
const unsigned long ALLOW  = 10000;   // motion ignored after valid card
const unsigned long REARM  = 15000;   // gap between intrusion alerts

MFRC522 rfid(SS_PIN, RST_PIN);
bool waiting = false, lastPir = false;
unsigned long motionAt = 0, allowUntil = 0, quietUntil = 0, offAt = 0, pingAt = 0, wifiAt = 0;

String post(const char* path, String body) {
  if (WiFi.status() != WL_CONNECTED) return "";
  WiFiClientSecure client;
  client.setInsecure();
  HTTPClient http;
  http.setConnectTimeout(10000);
  http.setTimeout(15000);
  http.begin(client, String(RENDER_URL) + path);
  http.addHeader("Content-Type", "application/x-www-form-urlencoded");
  int code = http.POST(String("key=") + KEY + "&zone=" + ZONE + "&source=esp32" + body);
  String res = code == 200 ? http.getString() : "";
  Serial.printf("%s -> %d %s\n", path, code, res.c_str());
  http.end();
  return res;
}

void signalOut(bool green, bool red, bool buzz, unsigned long ms) {
  digitalWrite(GREEN_LED, green);
  digitalWrite(RED_LED, red);
  digitalWrite(BUZZER, buzz);
  offAt = millis() + ms;
}

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(BUZZER, OUTPUT);
  pinMode(GREEN_LED, OUTPUT);
  pinMode(RED_LED, OUTPUT);
  SPI.begin();
  rfid.PCD_Init();
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_NAME, WIFI_PASS);
  Serial.print("Connecting to hotspot");
  for (int i = 0; i < 40 && WiFi.status() != WL_CONNECTED; i++) { delay(500); Serial.print("."); }
  Serial.println(WiFi.status() == WL_CONNECTED ? "\nConnected, ESP32 IP: " + WiFi.localIP().toString() : "\nNot connected, will retry");
}

void loop() {
  unsigned long now = millis();
  if (offAt && now >= offAt) { signalOut(false, false, false, 0); offAt = 0; }

  if (WiFi.status() != WL_CONNECTED && now - wifiAt > 10000) { wifiAt = now; WiFi.disconnect(); WiFi.begin(WIFI_NAME, WIFI_PASS); }
  if (now - pingAt > 5000) { pingAt = now; post("/api/ping", ""); }

  if (rfid.PICC_IsNewCardPresent() && rfid.PICC_ReadCardSerial()) {
    String uid = "";
    for (byte i = 0; i < rfid.uid.size; i++) {
      if (rfid.uid.uidByte[i] < 16) uid += "0";
      uid += String(rfid.uid.uidByte[i], HEX);
    }
    uid.toUpperCase();
    Serial.println("Card: " + uid);
    String res = post("/api/scan", "&uid=" + uid);
    if (res == "GRANTED") { waiting = false; signalOut(true, false, false, 3000); allowUntil = millis() + ALLOW; }
    else if (res == "CRITICAL") signalOut(false, true, true, 6000);
    else signalOut(false, true, true, 2000);        // denied, or server unreachable
    rfid.PICC_HaltA();
    rfid.PCD_StopCrypto1();
  }

  now = millis();
  bool pir = digitalRead(PIR_PIN);
  if (now > WARMUP && pir && !lastPir && !waiting && now > allowUntil && now > quietUntil) {
    waiting = true; motionAt = now;
    Serial.println("Motion: waiting for card");
  }
  lastPir = pir;

  if (waiting && millis() - motionAt > GRACE) {
    waiting = false;
    quietUntil = millis() + REARM;
    signalOut(false, true, true, 5000);
    post("/api/motion", "");
  }
}

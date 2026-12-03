# Naval Access Control — Demo Script

## 1. Dashboard Intro
- **Show**: `http://localhost:8080`
- **Say**: "This is the Naval Restricted-Zone Access Control dashboard. The ESP32 reads RFID cards and motion over a 2.4 GHz hotspot and sends events to the Java server, which logs them and controls the LEDs and buzzer."
- **Point out**: `ESP32 online` status pill, live signal path, and `Storage: Local files` (note: optional MySQL is supported via `config.properties` + Connector/J in `lib/`).

## 2. Denied Card
- **Action**: Scan an unregistered RFID card (or click **Scan unknown card**).
- **Say**: "An unregistered card is immediately denied—the red LED and buzzer activate, and the card's UID auto-fills into the registration form."

## 3. Register Card
- **Action**: In **Register Card**, verify the auto-filled UID, enter a Name, Rank, and Access Level, then click **Save Card** (make sure **Admin Key** is filled).
- **Say**: "Authorized personnel can be registered directly from the dashboard."

## 4. Granted Card
- **Action**: Scan the same card again (or click **Scan registered card**).
- **Say**: "Now that the card is registered, access is granted and the green LED turns on."

## 5. Critical Alert (3 Unknown Cards)
- **Action**: Scan an unknown card 3 times in a row (or click **Scan unknown card** 3 times).
- **Say**: "Three failed attempts within 60 seconds escalate from `DENIED` to a `CRITICAL` alert."

## 6. Intrusion Alert (Motion > 8s)
- **Action**: Trigger motion on the PIR sensor without scanning a card for 8 seconds (or click **Motion without card**).
- **Say**: "If motion is detected for more than 8 seconds without a valid card scan, the system raises an `INTRUSION` alert."

---

## If Something Breaks
- **`-> -1` in Serial Monitor**: ESP32 cannot reach the server — check `SERVER_IP` matches the laptop's current Wi-Fi IPv4 and port `8080` is allowed in Windows Firewall.
- **`-> 403` in Serial Monitor**: Wrong API key — make sure `KEY` in `naval_access.ino` matches `key` in `config.properties`.
- **RC522 not reading**: Check SPI wiring (`SDA=5, SCK=18, MOSI=23, MISO=19, RST=22`) and confirm RC522 is on **3V3** (not 5V).
- **Laptop IP changed**: Update `SERVER_IP` in `naval_access.ino` to the new Wi-Fi IPv4 printed by `run.bat` and re-upload.

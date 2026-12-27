# Naval Access Control Website

## Run (needs JDK 17+)
1. Turn on your phone hotspot (2.4 GHz; on iPhone enable "Maximize Compatibility").
2. Connect the laptop to the hotspot.
3. Windows: double-click run.bat.  Linux/Mac: ./run.sh
   Allow Java through the firewall (tick Private and Public).
4. Note the Wi-Fi address printed, e.g. 192.168.43.100.
5. In esp32/naval_access/naval_access.ino set WIFI_NAME, WIFI_PASS, SERVER_IP. Upload.
6. Open http://localhost:8080 (phone: http://LAPTOP_IP:8080). Enter your `API_KEY` in **Admin Key**.
7. Scan a card -> UID appears in "Register card" -> add name -> scan again -> GRANTED.

## Wiring used in the code
| Part | ESP32 |
|---|---|
| RC522 SDA, SCK, MOSI, MISO, RST | GPIO 5, 18, 23, 19, 22 |
| RC522 VCC / GND | 3V3 (not 5V) / GND |
| PIR OUT / VCC / GND | GPIO 27 / VIN (5V) / GND |
| Buzzer + / - | GPIO 25 / GND |
| Green LED (with 220 ohm) | GPIO 26 |
| Red LED (with 220 ohm) | GPIO 33 |

## MySQL (optional)
Without it, data is saved in the data/ folder.
Run `CREATE DATABASE naval;`, put the MySQL Connector/J jar in lib/, set db.url and db.password in config.properties. Tables are created automatically.

## Troubleshooting
- Serial Monitor (115200) shows `-> -1`: wrong SERVER_IP or firewall blocking.
- `-> 403`: KEY differs from config.properties.
- Not connecting to Wi-Fi: hotspot is 5 GHz, or name/password typo.
- IP can change when the hotspot restarts: recheck and re-upload.
- Card not read: check RC522 wiring and 3V3 power.

## Note
Communication is plain HTTP on your hotspot (fine for a demo, not encrypted). Change the default key.

# Naval Access Control — Demo Checklist

## Tonight
- [ ] Confirm `API_KEY` is set in your environment (or Render Environment Variables).
- [ ] In `esp32/naval_access/naval_access.ino`, set `WIFI_NAME`, `WIFI_PASS`, and `KEY` (matching `config.properties`).
- [ ] Wire the hardware per `README.md` (RC522 on **3V3**, not 5V).
- [ ] Run the Windows Firewall command once in an **Administrator** PowerShell:
  ```powershell
  netsh advfirewall firewall add rule name="Naval Access Control 8080" dir=in action=allow protocol=TCP localport=8080
  ```
- [ ] Do one full end-to-end test and record a backup video.

## Tomorrow Morning (in order)
1. **Phone hotspot first**: Turn on your **2.4 GHz** hotspot (on iPhone, enable *Maximize Compatibility*).
2. **Laptop**: Connect your laptop to that hotspot.
3. **Java server**: Double-click `run.bat` in `naval/`.
4. **Re-check `SERVER_IP`**: Compare the Wi-Fi IPv4 printed by the server with `SERVER_IP` in `naval_access.ino`. If the hotspot assigned a new IP, update `SERVER_IP` and re-upload to the ESP32.
5. **ESP32**: Power on the ESP32 and open Serial Monitor at **115200** baud. Confirm it prints `Connected, ESP32 IP: ...` and `/api/ping -> 200 OK`.

## Final Test Before Presenting
- [ ] Open `http://localhost:8080` in your browser; confirm `ESP32 online` appears.
- [ ] Enter the admin key in **Admin Key**.
- [ ] Scan one registered card -> `GRANTED` (green LED).
- [ ] Scan one unknown card -> `DENIED` (red LED + buzzer).

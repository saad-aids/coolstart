# CoolStart — AI Vehicle Health & Emergency Roadside SOS

**It is 7 AM on a foggy morning in Pune. Your car sputters, throws `P0562`, and won't crank—while you're already late.**  
CoolStart turns an Android phone + ₹400 ELM327 adapter (or the built-in **Cold Simulator**) into a bilingual (`EN | हिं`) AI mechanic and 1-tap emergency roadside dispatcher.

[![Built on AWS](https://img.shields.io/badge/Built%20on-AWS%20(ap--south--1)-FF9900?logo=amazonaws&logoColor=white)](#where-aws-fits)
[![Download Android APK](https://img.shields.io/badge/Download-Android%20APK-30D158?logo=android&logoColor=white)](#build-locally)
[![Watch Demo Video](https://img.shields.io/badge/Watch-Demo%20Video%20(1080p)-EF4444?logo=youtube&logoColor=white)](https://youtu.be/yCvok-JLU2s?si=wjAB72XZOUxiSva6)
[![Kotlin | Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-38BDF8?logo=kotlin&logoColor=white)](#build-locally)

[**Demo Video (1080p)**](https://youtu.be/yCvok-JLU2s?si=wjAB72XZOUxiSva6) · [**Architecture Video**](https://youtu.be/CikPz8Wc_Z0?si=CFHc3vnoOrYgx16O) · [**Download APK**](#build-locally) · [**Architecture**](#architecture) · [**Try Live API**](#try-the-live-api) · [**Build Locally**](#build-locally)

> **Demo Videos:** Updated 1080p HD demo showcasing live OBD-II diagnostics, AI Mechanic voice chat, SNS SOS `/ack` alerts, and 6-layer AWS `ap-south-1` architecture.  
> - **Latest 1080p HD Demo:** <https://youtu.be/yCvok-JLU2s?si=wjAB72XZOUxiSva6>  
> - **6-Layer AWS Architecture Walkthrough:** <https://youtu.be/CikPz8Wc_Z0?si=CFHc3vnoOrYgx16O>  
> - **First Demo Video:** <https://youtu.be/PrcCfVAfmis?si=re1E30iKZKH7oDBm>

---

## Real Moments

| Moment | What Happens | Tech & AWS Services |
| :--- | :--- | :--- |
| **Cold Morning Fail** (`11.3V, 4°C, P0562`) | Instant deterministic risk score (`78/100`), segmented breakdown bar, and offline fault explanation even with zero signal | `62-code local DTC Dictionary` · `risk.py` · `Haversine Garage Matcher` |
| **AI Mechanic Voice** (`EN \| हिं` + TTS) | Driver speaks in Hindi or English; receives concise, safe cold-start guidance spoken aloud hands-free | `SpeechRecognizer` · `TextToSpeech` · `API Gateway → Lambda → Amazon Bedrock (Nova / Claude 3.5 Haiku)` |
| **1-Tap SOS + Zero-App `/ack`** | Dispatches GPS pin + OBD2 snapshot to nearby Pune garages & family; mechanic confirms ETA via a browser link (no app install) | `AWS SNS` · `DynamoDB` · `POST /ack` (2-hour expiring token) |
| **Family Alert & Timeline** | Live 3-step timeline (`Fault Detected → Mechanic Live → SNS Alert Sent`) + `Waiting` / `Confirmed · 10 min` polling + WhatsApp/SMS drafts | `GET /sos/status` · `SharedPreferences` Emergency Contact |

---

## Screenshots

> Phone screenshots (`scan.png`, `mechanic.png`, `status_cards.png`, `sos.png`) can be added to `docs/assets/` and uncommented below.

<!--
| Cold Simulator & Live OBD2 Scan | AI Mechanic (`78/100` & Breakdown) |
| :---: | :---: |
| ![Scan Screen](docs/assets/scan.png) | ![AI Mechanic Screen](docs/assets/mechanic.png) |
| *SIMULATED / LIVE OBD2 mode, Voltage, Coolant & DTCs* | *Risk gauge, Score Breakdown, EN \| हिं TTS & DTC Dictionary* |

| Live Status Cards & Timeline | SOS Auto-Dispatch & Nearby Garages |
| :---: | :---: |
| ![Status Cards](docs/assets/status_cards.png) | ![SOS Screen](docs/assets/sos.png) |
| *Live AI Mechanic Voice, 3 status cards & timeline* | *1-Tap SOS, Haversine <= 10 km garages & Family alerts* |
-->

---

## Architecture

![CoolStart AWS Architecture](docs/assets/architecture.jpg)

```
Android App (Kotlin + Jetpack Compose)
  ├── Transports: BT Classic (SPP) · BLE (GATT) · Wi-Fi (TCP) · Cold Simulator (₹0 hardware)
  └── Offline Core: 62-code DTC Dictionary + OEM overlays + Pune District Garages + TTS
         │
         ▼  HTTPS (x-api-key · RateLimit 2/s)
Amazon API Gateway (ap-south-1)
  ├── POST /analyze        ──▶ AWS Lambda ──▶ risk.py + Amazon Bedrock (Nova) + fallback.py ──▶ DynamoDB
  ├── POST /mechanic-chat  ──▶ AWS Lambda ──▶ Amazon Bedrock + AWS SNS
  ├── POST /sos            ──▶ AWS Lambda ──▶ DynamoDB (SOS# + ACK# 2h TTL) + AWS SNS email (/ack link)
  ├── GET  /sos/status     ──▶ AWS Lambda ──▶ DynamoDB ("waiting" → "confirmed" + ETA)
  └── GET/POST /ack        ──▶ AWS Lambda ──▶ HTML ETA form (read-only GET, state change only on POST)
```

### Where AWS Fits

| AWS Service | Role in CoolStart |
| :--- | :--- |
| **Amazon API Gateway** | REST API (`ap-south-1`) with `x-api-key` auth, UsagePlan throttling, and public token-gated `/ack` |
| **AWS Lambda** | Serverless Python handlers for `/analyze`, `/sos`, `/sos/status`, `/ack`, and `/mechanic-chat` |
| **Amazon Bedrock** | Generates bilingual (`EN \| हिं`) safe cold-start guidance, voice replies, and SOS drafts with deterministic fallback |
| **Amazon DynamoDB** | Stores telemetry logs, `SOS#` state, and SHA-256 hashed `ACK#` tokens with 2-hour expiry |
| **Amazon SNS** | Sends instant SOS alert emails with Google Maps GPS pin, readings, and `/ack` confirmation link |

### AWS Console Proof (`ap-south-1` Mumbai)

- **Deployed Stack:** `coldstart` in `ap-south-1`
- **Live API Base URL:** `https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/`
- **Deployed Lambdas:** `analyzeColdStart`, `triggerWatchSOS`, `getSosStatus`, `confirmWatchSOS`

| AWS Lambda (`analyzeColdStart`, `triggerWatchSOS`, `confirmWatchSOS`) | Amazon API Gateway (`ap-south-1` / `prod`) |
| :---: | :---: |
| ![AWS Lambda Console](docs/assets/aws_lambda.png) | ![AWS API Gateway Console](docs/assets/aws_apigateway.png) |
| *Deployed serverless Python handlers in `ap-south-1`* | *REST API routes `/analyze`, `/sos`, `/sos/status`, `/ack`* |

| Amazon SNS (`SosTopic` Confirmed Subscription) | Architecture Diagram (`ap-south-1`) |
| :---: | :---: |
| ![AWS SNS Console](docs/assets/aws_sns.png) | ![CoolStart AWS Architecture](docs/assets/architecture.jpg) |
| *Confirmed email alert & `/ack` dispatch topic* | *End-to-end AWS serverless & Bedrock flow* |

---

## Try the Live API

Test the live `ap-south-1` endpoint directly with `curl` (replace `<YOUR_API_KEY>` with your API Gateway key):

```bash
curl -X POST "https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/mechanic-chat" \
  -H "x-api-key: <YOUR_API_KEY>" \
  -H "Content-Type: application/json" \
  -d '{
    "userMessage": "My car will not crank on a cold morning, battery is 11.3V and P0562 is active.",
    "dtcCode": "P0562",
    "dtcMeaning": "System Voltage Low",
    "vehicleStatus": "Battery 11.3V, Coolant 4C, Mode Cold Simulator",
    "location": "18.5204,73.8567",
    "triggerSos": false
  }'
```

Or test `/analyze` with the sample payload:

```bash
curl -X POST "https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/analyze" \
  -H "x-api-key: <YOUR_API_KEY>" \
  -H "Content-Type: application/json" \
  -d @backend/events/analyze.json
```

---

## Build Locally

> **No OBD2 hardware required:** The Android app includes a built-in **Cold Simulator** and **Pro Report Importer** so you can test every risk score, voice readout, and SOS flow immediately.

### Android App (`android/`)
1. Add your live API config to `android/local.properties` (git-ignored):
   ```properties
   coldstart.baseUrl=https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/
   coldstart.apiKey=<YOUR_API_KEY>
   ```
2. Build the debug APK (Gradle 8.5 + JDK 21):
   ```bash
   cd android
   ./gradlew assembleDebug
   ```
   Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`

### Backend (`backend/`)
```bash
cd backend
python -m unittest discover -s tests -v   # 12/12 unit tests (no AWS credentials needed)
sam validate --lint --region ap-south-1
```

---

## Repository Structure

```text
coldstart/
├── android/       # Kotlin + Jetpack Compose app (Scan, AI Mechanic, SOS, Gauges, Admin, 4x2 Widget)
├── backend/       # AWS SAM template, Lambda handlers, events, and unit tests
├── docs/assets/   # App screenshots (scan.png, mechanic.png, status_cards.png, sos.png)
└── README.md
```

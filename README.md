# Kinetic AI

Kinetic AI processes sensor events, stores them in PostgreSQL, detects unusually slow event processing, and displays latency alerts in a live dashboard.

## Current functionality

```text
POST /events → Kafka → event processing and PostgreSQL storage
                         → processing-time detection
                         → live alert in the dashboard
```

- Accepts sensor events containing a sensor ID, numeric value, and optional type.
- Validates and queues events for asynchronous processing.
- Stores processed events and provides a recent-event query.
- Optionally simulates processing delays.
- Detects latency anomalies using a configurable rolling window and threshold.
- Streams alerts to the dashboard with processing time, severity, and timestamp.

The latency measurement is for Kinetic AI's own event processing.

## API

The event service listens on port `3000` by default.

| Method | Path               | Description            |
| ------ | ------------------ | ---------------------- |
| `GET`  | `/`                | Backend identification |
| `GET`  | `/health`          | Event service health   |
| `POST` | `/events`          | Submit a sensor event  |
| `GET`  | `/events?limit=10` | Retrieve recent events |

Example request:

```json
{ "sensorId": "sensor-1", "value": 42, "type": "temperature" }
```

The gateway health endpoint is `GET /health`; live alerts are sent to the dashboard over WebSocket at `/alerts`.

_This project is undergoing migration._

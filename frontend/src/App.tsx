import { useEffect, useState } from 'react';
import './App.css';

interface Alert {
  processingTime: number;
  severity: string;
  timestamp: string;
}

function isAlert(value: unknown): value is Alert {
  if (typeof value !== 'object' || value === null) return false;
  const alert = value as Record<string, unknown>;
  return (
    typeof alert.processingTime === 'number' &&
    typeof alert.severity === 'string' &&
    typeof alert.timestamp === 'string'
  );
}

function App() {
  const [alerts, setAlerts] = useState<Alert[]>([]);

  useEffect(() => {
    function receiveAlert(data: unknown) {
      if (!isAlert(data)) {
        console.error('Received invalid alert', data);
        return;
      }
      setAlerts((previous) => [...previous, data]);
    }

    let active = true;
    let socket: WebSocket;
    let retryTimer: number | undefined;
    let retryDelay = 1000;

    function connect() {
      socket = new WebSocket(
        import.meta.env.VITE_ALERTS_WS_URL ?? 'ws://localhost:8080/alerts',
      );
      socket.onopen = () => {
        retryDelay = 1000;
        console.log('Connected to Server');
      };
      socket.onmessage = (event: MessageEvent<string>) => {
        try {
          const data: unknown = JSON.parse(event.data);
          receiveAlert(data);
        } catch (error) {
          console.error('Could not parse alert', error);
        }
      };
      socket.onerror = (error) => console.error('WebSocket error', error);
      socket.onclose = () => {
        if (active) {
          retryTimer = window.setTimeout(connect, retryDelay);
          retryDelay = Math.min(retryDelay * 2, 30000);
        }
      };
    }

    connect();
    return () => {
      active = false;
      window.clearTimeout(retryTimer);
      socket.close();
    };
  }, []);

  return (
    <div>
      <h1>Alerts</h1>
      {alerts.map((alert, index) => (
        <div key={index}>
          <p>Processing Time: {alert.processingTime}</p>
          <p>Severity: {alert.severity}</p>
          <p>Timestamp: {alert.timestamp}</p>
          <hr />
        </div>
      ))}
    </div>
  );
}

export default App;

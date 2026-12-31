import React from 'react';
import { Diamond, Zap } from 'lucide-react';

export default function Header({ dbConnected, chaosEnabled, chaosUpdating, onToggleChaos }) {
  return (
    <header className="global-header">
      <div className="brand-group">
        <div className="brand-mark" aria-hidden="true">
          <Diamond size={18} strokeWidth={2.4} />
        </div>
        <div className="brand-text">
          <h1 className="brand-title">OpsLedger</h1>
          <span className="brand-subtitle">AI Operations Workspace</span>
        </div>
      </div>

      <div className="header-right">
        <div
          className={`db-status ${dbConnected ? 'connected' : 'disconnected'}`}
          role="status"
          aria-live="polite"
        >
          <span className={`status-dot ${dbConnected ? 'success' : 'error'}`} />
          <span>{dbConnected ? 'Database connected' : 'Database offline'}</span>
        </div>

        <div className={`chaos-box ${chaosEnabled ? 'active' : ''}`}>
          <span className="chaos-label">
            <Zap size={13} />
            Chaos Mode
          </span>
          <button
            type="button"
            className="chaos-switch-wrap"
            role="switch"
            aria-checked={chaosEnabled}
            aria-label={`Toggle Chaos Mode (currently ${chaosEnabled ? 'ON' : 'OFF'})`}
            disabled={chaosUpdating}
            onClick={() => onToggleChaos(!chaosEnabled)}
          >
            <span className="switch-track">
              <span className="switch-thumb" />
            </span>
            <span className="chaos-state">{chaosEnabled ? 'ON' : 'OFF'}</span>
          </button>
        </div>
      </div>
    </header>
  );
}

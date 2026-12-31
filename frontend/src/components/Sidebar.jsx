import React from 'react';
import { Plus } from 'lucide-react';

function scenarioDotClass(id) {
  if (id === 'chaos-503' || id === 'chaos-timeout') return 'warning';
  if (id === 'policy-conflict') return 'accent';
  if (id?.startsWith('injection')) return 'error';
  if (id === 'idempotency-demo' || id === 'valid-refund') return 'success';
  return 'muted';
}

export default function Sidebar({
  presets,
  activePresetId,
  chaosEnabled,
  sending,
  onNewConversation,
  onSelectPreset,
}) {
  return (
    <aside className="panel sidebar" aria-label="Workspace controls and test scenarios">
      <button
        type="button"
        className="btn btn-primary new-chat-btn"
        onClick={onNewConversation}
      >
        <Plus size={15} strokeWidth={2.5} />
        New conversation
      </button>

      <div className="sidebar-section scenarios">
        <div className="section-label scenarios-label">Test scenarios</div>
        {presets.map((preset) => {
          const isActive = activePresetId === preset.id;
          return (
            <button
              key={preset.id}
              type="button"
              className={`scenario-card ${isActive ? 'active' : ''}`}
              disabled={sending}
              onClick={() => onSelectPreset(preset)}
              title={
                preset.enableChaos && !chaosEnabled
                  ? `${preset.description} — Enables Chaos Mode before running.`
                  : preset.description
              }
            >
              <div className="scenario-top">
                <div className="scenario-title-row">
                  <span className={`status-dot ${scenarioDotClass(preset.id)}`} />
                  <span className="scenario-title">{preset.label}</span>
                </div>
                {preset.enableChaos && <span className="chaos-chip">Chaos</span>}
              </div>
              <div className="scenario-meta">{preset.description}</div>
            </button>
          );
        })}
      </div>

      <div className="sidebar-footer">
        <span>OpsLedger · Local workspace</span>
        <span className="mono">{chaosEnabled ? 'CHAOS' : 'SAFE'}</span>
      </div>
    </aside>
  );
}

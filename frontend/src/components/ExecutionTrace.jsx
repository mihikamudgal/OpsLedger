import React, { useState } from 'react';
import { ChevronDown, ChevronRight, ShieldAlert, RotateCw, Clock, CheckCircle2, XCircle } from 'lucide-react';
import { getStatusMeta } from '../utils/format.jsx';

function stepIcon(step) {
  const s = String(step.status || '').toUpperCase();
  if (step.stepName?.includes('security') && s === 'BLOCKED') return <ShieldAlert size={13} color="#F07878" />;
  if (s.includes('503') || s.includes('504') || step.attempt > 1) return <RotateCw size={13} color="#E3B55B" />;
  if (['OK', 'COMMITTED', 'ANSWERED', 'FOUND', 'ELIGIBLE'].includes(s)) return <CheckCircle2 size={13} color="#53C89B" />;
  if (['FAILED', 'ERROR', 'BLOCKED', 'CONFLICT', 'REJECTED'].includes(s)) return <XCircle size={13} color="#F07878" />;
  return <Clock size={13} color="#929FB7" />;
}

export default function ExecutionTrace({ trace, stepsUsed, maxSteps, latencyMs }) {
  const [open, setOpen] = useState(false);

  if (!trace || trace.length === 0) return null;

  const totalRetries = trace.reduce((acc, s) => Math.max(acc, Math.max(0, (s.attempt || 1) - 1)), 0);
  const totalDuration = typeof latencyMs === 'number'
    ? latencyMs
    : trace.reduce((acc, s) => acc + (Number(s.durationMs) || 0), 0);

  return (
    <div className="trace-wrap">
      <button
        type="button"
        className="trace-toggle"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
      >
        {open ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
        <span>{open ? 'Hide execution trace' : `View execution trace (${trace.length} steps)`}</span>
      </button>

      {open && (
        <div className="trace-panel">
          <div className="trace-summary">
            <span>Steps: {stepsUsed ?? trace.length}/{maxSteps ?? 5}</span>
            <span>Retries: {totalRetries}</span>
            <span>Duration: {totalDuration} ms</span>
          </div>

          {trace.map((step, i) => {
            const meta = getStatusMeta(step.status);
            const hasMeta = step.metadata && Object.keys(step.metadata).length > 0;
            return (
              <div key={i} className="trace-step">
                <div className="trace-step-head">
                  <span className="trace-step-name">
                    {stepIcon(step)}
                    <span>{step.stepName}</span>
                    <span className={`status-badge ${meta.tone}`} title={`Raw backend status: ${meta.raw}`}>
                      {meta.label}
                    </span>
                  </span>
                  <span className="trace-step-metrics">
                    attempt {step.attempt ?? 1} · {step.durationMs ?? 0} ms
                  </span>
                </div>
                {step.detail && <div className="trace-step-detail">{step.detail}</div>}
                {hasMeta && (
                  <pre className="trace-json">{JSON.stringify(step.metadata, null, 2)}</pre>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

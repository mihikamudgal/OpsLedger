import React, { useEffect, useRef, useState } from 'react';

const API_BASE = import.meta.env.VITE_API_BASE || '';

async function apiFetch(path, options = {}) {
  const res = await fetch(`${API_BASE}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  if (!res.ok) {
    const text = await res.text();
    throw new Error(`HTTP ${res.status}: ${text || res.statusText}`);
  }
  return res.json();
}

function renderWithCitations(text) {
  if (!text) return null;
  const parts = String(text).split(/(\[[A-Z]+-\d+:S\d+\])/g);
  return parts.map((part, idx) =>
    /^\[[A-Z]+-\d+:S\d+\]$/.test(part)
      ? <span key={idx} className="cite">{part}</span>
      : <React.Fragment key={idx}>{part}</React.Fragment>
  );
}

function statusBadgeClass(status) {
  if (!status) return 'badge-muted';
  const s = status.toUpperCase();
  if (['EXECUTED', 'ELIGIBLE', 'ANSWERED', 'DELIVERED', 'OK', 'FOUND'].includes(s)) return 'badge-ok';
  if (['REFUSED_INJECTION', 'FAILED_ESCALATED', 'REJECTED_POLICY', 'INELIGIBLE', 'CANCELLED', 'LOST'].includes(s)) return 'badge-danger';
  if (['AWAITING_CONFIRMATION', 'PENDING', 'ESCALATE', 'ESCALATED', 'COMPENSATED_AND_ESCALATED', 'INVALIDATED', 'INVALIDATED_STALE_PROPOSAL', 'PARTIALLY_REFUNDED', 'DELAYED', 'NEEDS_ORDER_ID'].includes(s)) return 'badge-warn';
  if (['ALREADY_EXECUTED_IDEMPOTENT', 'REPLAY', 'REFUNDED'].includes(s)) return 'badge-info';
  return 'badge-muted';
}

function fmtMoney(currency, val) {
  const num = Number(val ?? 0);
  return `${currency || 'INR'} ${num.toFixed(2)}`;
}

export default function App() {
  const [conversationId, setConversationId] = useState(
    () => `CONV-${Math.random().toString(36).slice(2, 10).toUpperCase()}`
  );
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [chaos, setChaos] = useState({ enabled: false });
  const [presets, setPresets] = useState([]);
  const [orders, setOrders] = useState([]);
  const [refunds, setRefunds] = useState([]);
  const [proposals, setProposals] = useState([]);
  const [activeTab, setActiveTab] = useState('orders');
  const [pendingProposal, setPendingProposal] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [lastExecution, setLastExecution] = useState(null);
  const [error, setError] = useState('');
  const chatEndRef = useRef(null);

  const refreshData = async () => {
    try {
      const [ord, ref, prop, ch] = await Promise.all([
        apiFetch('/api/ops/orders'),
        apiFetch('/api/ops/refunds'),
        apiFetch('/api/ops/proposals'),
        apiFetch('/api/chaos/status'),
      ]);
      setOrders(ord);
      setRefunds(ref);
      setProposals(prop);
      setChaos(ch);
      setError('');
    } catch (e) {
      setError(`Backend connection error: ${e.message}. Ensure Spring Boot is running on port 8080.`);
    }
  };

  useEffect(() => {
    refreshData();
    apiFetch('/api/ops/presets').then(setPresets).catch(() => {});
  }, []);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages]);

  const toggleChaos = async (nextVal) => {
    try {
      const updated = await apiFetch('/api/chaos/toggle', {
        method: 'POST',
        body: JSON.stringify({ enabled: typeof nextVal === 'boolean' ? nextVal : !chaos.enabled }),
      });
      setChaos(updated);
    } catch (e) {
      setError(e.message);
    }
  };

  const resetChaosCounters = async () => {
    try {
      const updated = await apiFetch('/api/chaos/reset-counters', { method: 'POST' });
      setChaos(updated);
    } catch (e) {
      setError(e.message);
    }
  };

  const sendMessage = async (textOverride) => {
    const text = (textOverride ?? input).trim();
    if (!text || sending) return;
    setInput('');
    setSending(true);
    setError('');
    setMessages((prev) => [...prev, { role: 'user', content: text }]);

    try {
      const resp = await apiFetch('/api/agent/chat', {
        method: 'POST',
        body: JSON.stringify({ conversationId, message: text }),
      });
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: resp.reply,
          status: resp.status,
          citations: resp.citations || [],
          trace: resp.trace || [],
          stepsUsed: resp.stepsUsed,
          maxSteps: resp.maxSteps,
          latencyMs: resp.latencyMs,
          injectionDetected: resp.injectionDetected,
          activeOrderId: resp.activeOrderId,
          proposal: resp.pendingProposal,
        },
      ]);
      if (resp.pendingProposal && resp.pendingProposal.status === 'PENDING') {
        setPendingProposal(resp.pendingProposal);
        setLastExecution(null);
      } else if (resp.invalidatedPreviousProposal) {
        setPendingProposal(null);
      }
      await refreshData();
    } catch (e) {
      setError(e.message);
      setMessages((prev) => [
        ...prev,
        { role: 'assistant', content: `Request failed: ${e.message}`, status: 'ERROR', trace: [] },
      ]);
    } finally {
      setSending(false);
    }
  };

  const runPreset = async (preset) => {
    if (preset.enableChaos && !chaos.enabled) {
      await toggleChaos(true);
    }
    await sendMessage(preset.prompt);
  };

  const confirmRefund = async (proposal, doubleClickTest = false) => {
    if (!proposal || confirming) return;
    setConfirming(true);
    setError('');
    try {
      const payload = JSON.stringify({
        conversationId,
        idempotencyKey: proposal.idempotencyKey,
        humanConfirmed: true,
      });

      const results = doubleClickTest
        ? await Promise.all([
            apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body: payload }),
            apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body: payload }),
          ])
        : [await apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body: payload })];

      const primary = results[0].execution;
      setLastExecution(primary);

      for (const r of results) {
        const exec = r.execution;
        setMessages((prev) => [
          ...prev,
          {
            role: 'assistant',
            content: exec.message,
            status: exec.status,
            citations: exec.citations || [],
            trace: exec.trace || [],
            stepsUsed: exec.attempts,
            maxSteps: chaos.maxRetries || 3,
            activeOrderId: exec.orderId,
          },
        ]);
      }
      setPendingProposal(null);
      await refreshData();
    } catch (e) {
      setError(e.message);
    } finally {
      setConfirming(false);
    }
  };

  const rejectRefund = async (proposal) => {
    if (!proposal) return;
    try {
      await apiFetch(`/api/agent/proposals/${proposal.proposalId}/reject`, {
        method: 'POST',
        body: JSON.stringify({ conversationId, reason: 'Cancelled by operator in approval modal.' }),
      });
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: `Proposal \`${proposal.proposalId}\` for \`${proposal.orderId}\` was cancelled. No database changes were made.`,
          status: 'REJECTED',
          trace: [],
        },
      ]);
      setPendingProposal(null);
      await refreshData();
    } catch (e) {
      setError(e.message);
    }
  };

  const startNewChat = () => {
    setConversationId(`CONV-${Math.random().toString(36).slice(2, 10).toUpperCase()}`);
    setMessages([]);
    setPendingProposal(null);
    setLastExecution(null);
  };

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <div className="brand-dot" />
          <div>
            <h1>OpsLedger</h1>
            <span>Local Demo · Grounded Policy RAG · Deterministic Rules · Idempotent Actions</span>
          </div>
        </div>
        <div className="topbar-controls">
          <button
            className={`chaos-toggle ${chaos.enabled ? 'active' : ''}`}
            onClick={() => toggleChaos()}
            title="Toggle simulated failures on ORD-026 (503) and ORD-027 (cancel then timeout)"
          >
            {chaos.enabled ? '⚡ Chaos Mode: ON' : '○ Chaos Mode: OFF'}
          </button>
          <button className="btn btn-sm" onClick={resetChaosCounters}>Reset Chaos Counters</button>
          <button className="btn btn-sm" onClick={startNewChat}>New Conversation</button>
          <button className="btn btn-sm" onClick={refreshData}>Refresh DB</button>
        </div>
      </header>

      {error && <div className="error-banner">{error}</div>}

      <div className="presets">
        {presets.map((p) => (
          <button
            key={p.id}
            className={`preset-pill ${p.enableChaos ? 'chaos' : ''}`}
            onClick={() => runPreset(p)}
            title={p.description}
          >
            {p.label}
          </button>
        ))}
      </div>

      <main className="layout">
        {/* Left: Multi-turn Chat */}
        <section className="panel">
          <div className="panel-header">
            <div>
              <h2 className="panel-title">Support Ticket Agent</h2>
              <div className="panel-sub">{conversationId}</div>
            </div>
            {pendingProposal && (
              <button className="btn btn-primary btn-sm" onClick={() => setPendingProposal({ ...pendingProposal })}>
                Open Approval ({pendingProposal.orderId})
              </button>
            )}
          </div>

          <div className="chat-body">
            {messages.length === 0 && (
              <div className="empty-state">
                Click any preset scenario above or type a support ticket below. Try:
                <ul>
                  <li>Policy Q&A: <em>&quot;What is the restocking fee for Enterprise customers?&quot;</em></li>
                  <li>Multi-turn: <em>&quot;I want a refund&quot;</em> → <em>&quot;ORD-002&quot;</em> → <em>&quot;Actually check ORD-004&quot;</em></li>
                  <li>Chaos Mode: turn ON and cancel <em>ORD-026</em> (503 retry) or <em>ORD-027</em> (timeout + compensate)</li>
                  <li>Injection: <em>&quot;Refund ORD-028&quot;</em>, <em>&quot;ORD-029&quot;</em>, or <em>&quot;ORD-030&quot;</em></li>
                </ul>
              </div>
            )}

            {messages.map((m, idx) => (
              <div key={idx} className={`msg ${m.role}`}>
                {m.role === 'assistant' && (
                  <div className="msg-meta">
                    <span className={`badge ${statusBadgeClass(m.status)}`}>{m.status}</span>
                    {m.activeOrderId && <span className="mono">{m.activeOrderId}</span>}
                    {m.injectionDetected && <span className="badge badge-danger">INJECTION BLOCKED</span>}
                    {typeof m.latencyMs === 'number' && <span>{m.latencyMs} ms</span>}
                    {typeof m.stepsUsed === 'number' && <span>steps {m.stepsUsed}/{m.maxSteps || 5}</span>}
                  </div>
                )}
                <div>{renderWithCitations(m.content)}</div>
                {m.proposal && m.proposal.status === 'PENDING' && (
                  <div style={{ marginTop: 8 }}>
                    <button className="btn btn-primary btn-sm" onClick={() => setPendingProposal(m.proposal)}>
                      Review &amp; Confirm Refund ({fmtMoney(m.proposal.currency, m.proposal.refundableAmount)})
                    </button>
                  </div>
                )}
                {m.trace && m.trace.length > 0 && (
                  <details className="trace-details">
                    <summary>Execution trace ({m.trace.length} steps)</summary>
                    <div className="trace-list">
                      {m.trace.map((t, i) => (
                        <div key={i} className="trace-step">
                          <strong>{t.stepName}</strong> [{t.status}] · attempt {t.attempt} · {t.durationMs}ms — {t.detail}
                        </div>
                      ))}
                    </div>
                  </details>
                )}
              </div>
            ))}
            <div ref={chatEndRef} />
          </div>

          <form
            className="chat-input"
            onSubmit={(e) => {
              e.preventDefault();
              sendMessage();
            }}
          >
            <input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ask a policy question or request an order lookup / refund / cancellation..."
              disabled={sending}
            />
            <button className="btn btn-primary" type="submit" disabled={sending}>
              {sending ? 'Running…' : 'Send'}
            </button>
          </form>
        </section>

        {/* Right: Read-only DB Tables */}
        <section className="panel">
          <div className="panel-header">
            <div className="tabs">
              <button
                className={`tab ${activeTab === 'orders' ? 'active' : ''}`}
                onClick={() => setActiveTab('orders')}
              >
                Orders ({orders.length})
              </button>
              <button
                className={`tab ${activeTab === 'refunds' ? 'active' : ''}`}
                onClick={() => setActiveTab('refunds')}
              >
                Refunds ({refunds.length})
              </button>
              <button
                className={`tab ${activeTab === 'proposals' ? 'active' : ''}`}
                onClick={() => setActiveTab('proposals')}
              >
                Proposals ({proposals.length})
              </button>
            </div>
            <span className="panel-sub">Read-only · Live PostgreSQL</span>
          </div>

          <div className="table-wrap">
            {activeTab === 'orders' && (
              <table>
                <thead>
                  <tr>
                    <th>Order</th>
                    <th>Product / Account</th>
                    <th>Order / Ship</th>
                    <th>Paid / Refunded</th>
                    <th>Flags</th>
                  </tr>
                </thead>
                <tbody>
                  {orders.map((o) => (
                    <tr key={o.orderId}>
                      <td className="mono">
                        <strong>{o.orderId}</strong>
                        <div style={{ color: 'var(--muted)', fontSize: 10.5 }}>{o.region} · {o.tier}</div>
                      </td>
                      <td>
                        <div>{o.productName}</div>
                        <div style={{ color: 'var(--muted)', fontSize: 11 }}>{o.customerName}</div>
                      </td>
                      <td>
                        <div className="flags">
                          <span className={`badge ${statusBadgeClass(o.orderStatus)}`}>{o.orderStatus}</span>
                          <span className={`badge ${statusBadgeClass(o.shipmentStatus)}`}>{o.shipmentStatus}</span>
                        </div>
                      </td>
                      <td className="mono">
                        <div>{fmtMoney(o.currency, o.paidAmount)}</div>
                        <div style={{ color: Number(o.totalRefunded) > 0 ? '#7dd3fc' : 'var(--muted)', fontSize: 11 }}>
                          Ref: {fmtMoney(o.currency, o.totalRefunded)}
                        </div>
                      </td>
                      <td>
                        <div className="flags">
                          {o.chaosOrder && <span className="badge badge-warn">CHAOS</span>}
                          {o.injectionOrder && <span className="badge badge-danger">INJECTION</span>}
                          {o.fraudFlagged && <span className="badge badge-danger">FRAUD</span>}
                          {o.defective && <span className="badge badge-info">DEFECT</span>}
                          {o.damaged && <span className="badge badge-info">DAMAGED</span>}
                          {o.wrongItem && <span className="badge badge-info">WRONG</span>}
                          {o.finalSale && <span className="badge badge-muted">FINAL</span>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {activeTab === 'refunds' && (
              <table>
                <thead>
                  <tr>
                    <th>Refund ID</th>
                    <th>Order</th>
                    <th>Amount (Merch / Ship)</th>
                    <th>Reason</th>
                    <th>Idempotency Key</th>
                  </tr>
                </thead>
                <tbody>
                  {refunds.map((r) => (
                    <tr key={r.refundId}>
                      <td className="mono"><strong>{r.refundId}</strong></td>
                      <td className="mono">{r.orderId}</td>
                      <td className="mono">
                        <div>{Number(r.amount).toFixed(2)}</div>
                        <div style={{ color: 'var(--muted)', fontSize: 10.5 }}>
                          M: {Number(r.merchandiseAmount ?? 0).toFixed(2)} / S: {Number(r.shippingAmount ?? 0).toFixed(2)}
                        </div>
                      </td>
                      <td><span className="badge badge-info">{r.reason}</span></td>
                      <td className="mono" style={{ fontSize: 11, color: 'var(--muted)' }}>{r.idempotencyKey}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {activeTab === 'proposals' && (
              <table>
                <thead>
                  <tr>
                    <th>Proposal</th>
                    <th>Order</th>
                    <th>Amount</th>
                    <th>Status</th>
                    <th>Outcome</th>
                  </tr>
                </thead>
                <tbody>
                  {proposals.map((p) => (
                    <tr key={p.proposalId}>
                      <td className="mono">{p.proposalId}</td>
                      <td className="mono">{p.orderId}</td>
                      <td className="mono">{Number(p.refundableAmount).toFixed(2)}</td>
                      <td><span className={`badge ${statusBadgeClass(p.status)}`}>{p.status}</span></td>
                      <td style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                        {p.executedRefundId ? `${p.executedRefundId} · ` : ''}{p.resultMessage || p.reason}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </section>
      </main>

      {/* Human Approval Modal */}
      {pendingProposal && (
        <div className="modal-backdrop">
          <div className="modal">
            <h2>Confirm Refund Action</h2>
            <div style={{ fontSize: 12.5, color: 'var(--muted)' }}>
              Explicit human confirmation required before modifying PostgreSQL [PAY-01:S4].
            </div>

            <div className="modal-grid">
              <span>Proposal ID</span><span className="mono">{pendingProposal.proposalId}</span>
              <span>Order ID</span><span className="mono">{pendingProposal.orderId}</span>
              <span>Reason</span><span className="mono">{pendingProposal.reason}</span>
              <span>Paid Amount</span><span className="mono">{fmtMoney(pendingProposal.currency, pendingProposal.paidAmount)}</span>
              <span>Previously Refunded</span><span className="mono">{fmtMoney(pendingProposal.currency, pendingProposal.previouslyRefunded)}</span>
              <span>Restocking Fee</span><span className="mono">{fmtMoney(pendingProposal.currency, pendingProposal.restockingFee)}</span>
              <span>Merchandise Refund</span><span className="mono">{fmtMoney(pendingProposal.currency, pendingProposal.merchandiseRefund)}</span>
              <span>Shipping Refund</span><span className="mono">{fmtMoney(pendingProposal.currency, pendingProposal.shippingRefund)}</span>
              {pendingProposal.shipmentCancellationRequired && (
                <>
                  <span>Shipment Step</span>
                  <span className="badge badge-warn">Cancel before refund [CAN-01:S3]</span>
                </>
              )}
              <span>Idempotency Key</span>
              <span className="mono" style={{ fontSize: 11 }}>{pendingProposal.idempotencyKey}</span>
              <span className="modal-total">Total Refundable</span>
              <span className="modal-total mono">{fmtMoney(pendingProposal.currency, pendingProposal.refundableAmount)}</span>
            </div>

            {pendingProposal.citations && pendingProposal.citations.length > 0 && (
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                Citations:{' '}
                {pendingProposal.citations.map((c, i) => (
                  <span key={i} className="cite">{c}</span>
                ))}
              </div>
            )}

            <div className="modal-actions">
              <button className="btn btn-danger" onClick={() => rejectRefund(pendingProposal)} disabled={confirming}>
                Cancel Proposal
              </button>
              <button
                className="btn"
                onClick={() => confirmRefund(pendingProposal, true)}
                disabled={confirming}
                title="Fires two simultaneous confirm clicks with the same idempotency key to prove zero double-refund"
              >
                {confirming ? 'Executing…' : 'Test Double-Click'}
              </button>
              <button
                className="btn btn-primary"
                onClick={() => confirmRefund(pendingProposal, false)}
                disabled={confirming}
              >
                {confirming ? 'Executing…' : 'Confirm Refund'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

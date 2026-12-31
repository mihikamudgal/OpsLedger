import React, { useEffect, useRef } from 'react';
import { Sparkles, ArrowUp, Loader2, ShieldAlert, RotateCcw, CheckCircle2, AlertTriangle, XCircle } from 'lucide-react';
import ExecutionTrace from './ExecutionTrace.jsx';
import { fmtMoney, getStatusMeta, renderSafeMarkdown } from '../utils/format.jsx';

function StatusIcon({ tone, status }) {
  const s = String(status || '').toUpperCase();
  if (s === 'REFUSED_INJECTION') return <ShieldAlert size={11} />;
  if (tone === 'success') return <CheckCircle2 size={11} />;
  if (tone === 'warning') return <AlertTriangle size={11} />;
  if (tone === 'error') return <XCircle size={11} />;
  return null;
}

export default function ChatPanel({
  conversationId,
  messages,
  input,
  sending,
  pendingProposal,
  onInputChange,
  onSend,
  onRetry,
  onOpenApproval,
}) {
  const endRef = useRef(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, sending]);

  return (
    <section className="panel" aria-label="Multi-turn support agent workspace">
      <div className="panel-header">
        <div>
          <h2 className="panel-title">Support Agent</h2>
          <div className="panel-sub">
            <span>Policy-grounded · Multi-turn</span>
            <span className="conv-id">{conversationId}</span>
          </div>
        </div>
        {pendingProposal && pendingProposal.status === 'PENDING' && (
          <button
            type="button"
            className="btn btn-secondary-warm btn-sm"
            onClick={() => onOpenApproval(pendingProposal)}
          >
            Review {pendingProposal.orderId}
          </button>
        )}
      </div>

      <div className={`chat-stream ${messages.length === 0 ? 'is-empty' : ''}`}>
        {messages.length === 0 ? (
          <div className="empty-workspace">
            <div className="empty-icon">
              <Sparkles size={20} />
            </div>
            <h3 className="empty-title">Ready to resolve support tickets</h3>
            <p className="empty-desc">
              Ask a policy question, look up an order, or run a test scenario from the sidebar.
              All refund calculations and safety checks execute deterministically in backend code.
            </p>
            <div className="empty-prompts">
              <button type="button" className="btn btn-sm" onClick={() => onSend('Check refund eligibility for my order.')}>
                Missing order ID flow
              </button>
              <button type="button" className="btn btn-sm" onClick={() => onSend('What is the return window for Enterprise customers compared to Standard?')}>
                Enterprise vs Standard
              </button>
              <button type="button" className="btn btn-sm" onClick={() => onSend('Can customers receive refunds in Bitcoin?')}>
                Unanswerable policy
              </button>
            </div>
          </div>
        ) : (
          messages.map((m, idx) => {
            if (m.role === 'user') {
              return (
                <div key={idx} className="msg-row user">
                  <div className="msg-bubble-user">{m.content}</div>
                </div>
              );
            }

            const meta = getStatusMeta(m.status);
            return (
              <div key={idx} className="msg-row assistant">
                <div className="agent-avatar" aria-hidden="true">
                  <Sparkles size={14} strokeWidth={2.2} />
                </div>
                <div className="msg-assistant-body">
                  <div className="msg-assistant-header">
                    <span className="agent-name">OpsLedger Agent</span>
                    <span
                      className={`status-badge ${meta.tone}`}
                      title={`Raw backend status: ${meta.raw}`}
                    >
                      <StatusIcon tone={meta.tone} status={m.status} />
                      {meta.label}
                    </span>
                    {m.injectionDetected && (
                      <span className="status-badge error">
                        <ShieldAlert size={11} />
                        Untrusted Data Refused
                      </span>
                    )}
                    {m.activeOrderId && (
                      <span className="msg-tech-meta">{m.activeOrderId}</span>
                    )}
                    {m.status && (
                      <span className="msg-tech-meta" title="Original backend status value">
                        {m.status}
                      </span>
                    )}
                  </div>

                  <div className="msg-content">{renderSafeMarkdown(m.content)}</div>

                  {m.citations && m.citations.length > 0 && (
                    <div className="citation-row">
                      {m.citations.map((c, ci) => (
                        <span key={ci} className="cite-pill">{c}</span>
                      ))}
                    </div>
                  )}

                  {m.proposal && m.proposal.status === 'PENDING' && (
                    <div className="proposal-card">
                      <div className="proposal-card-info">
                        <div className="proposal-card-title">
                          <span>Refund proposal</span>
                          <span className="mono" style={{ color: '#53C89B' }}>
                            {fmtMoney(m.proposal.currency, m.proposal.refundableAmount)}
                          </span>
                        </div>
                        <div className="proposal-card-sub">
                          {m.proposal.orderId} · {m.proposal.proposalId} · {m.proposal.reason}
                        </div>
                      </div>
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => onOpenApproval(m.proposal)}
                      >
                        Review action
                      </button>
                    </div>
                  )}

                  {m.status === 'ERROR' && m.retryPrompt && (
                    <div>
                      <button
                        type="button"
                        className="btn btn-sm"
                        disabled={sending}
                        onClick={() => onRetry(m.retryPrompt)}
                      >
                        <RotateCcw size={12} />
                        Retry request
                      </button>
                    </div>
                  )}

                  <ExecutionTrace
                    trace={m.trace}
                    stepsUsed={m.stepsUsed}
                    maxSteps={m.maxSteps}
                    latencyMs={m.latencyMs}
                  />
                </div>
              </div>
            );
          })
        )}

        {sending && (
          <div className="msg-row assistant">
            <div className="agent-avatar" aria-hidden="true">
              <Sparkles size={14} strokeWidth={2.2} />
            </div>
            <div className="thinking-row">
              <Loader2 size={14} className="spin" color="#ED7F49" />
              <span>Checking policy rules and backend records…</span>
            </div>
          </div>
        )}

        <div ref={endRef} />
      </div>

      <form
        className="chat-composer"
        onSubmit={(e) => {
          e.preventDefault();
          onSend();
        }}
      >
        <div className="composer-box">
          <input
            value={input}
            onChange={(e) => onInputChange(e.target.value)}
            placeholder="Ask a policy or order question…"
            disabled={sending}
            aria-label="Message OpsLedger agent"
          />
          <button
            type="submit"
            className="btn btn-primary send-btn"
            disabled={sending || !input.trim()}
            aria-label="Send message"
          >
            {sending ? <Loader2 size={15} className="spin" /> : <ArrowUp size={16} strokeWidth={2.5} />}
          </button>
        </div>
      </form>
    </section>
  );
}

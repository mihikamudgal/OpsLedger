import React from 'react';
import { ShieldCheck, AlertTriangle, X, Loader2, CopyCheck, Ban } from 'lucide-react';
import { fmtMoneyExact } from '../utils/format.jsx';

export default function ApprovalModal({ proposal, confirming, onConfirm, onCancel, onClose }) {
  if (!proposal) return null;

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="approval-modal-title"
      onClick={(e) => {
        if (e.target === e.currentTarget && !confirming) onClose();
      }}
    >
      <div className="modal-card">
        <div className="modal-header">
          <div>
            <h2 id="approval-modal-title" className="modal-title">
              <ShieldCheck size={18} color="#ED7F49" />
              Confirm refund action
            </h2>
            <p className="modal-sub">
              Explicit human confirmation is required before writing to PostgreSQL.
            </p>
          </div>
          <button
            type="button"
            className="btn btn-icon"
            aria-label="Close approval modal"
            disabled={confirming}
            onClick={onClose}
          >
            <X size={15} />
          </button>
        </div>

        <div className="modal-breakdown">
          <span className="modal-label">Proposal ID</span>
          <span className="modal-value">{proposal.proposalId}</span>

          <span className="modal-label">Order ID</span>
          <span className="modal-value">{proposal.orderId}</span>

          <span className="modal-label">Reason</span>
          <span className="modal-value">{proposal.reason}</span>

          <span className="modal-label">Paid amount</span>
          <span className="modal-value">{fmtMoneyExact(proposal.currency, proposal.paidAmount)}</span>

          <span className="modal-label">Previously refunded</span>
          <span className="modal-value">{fmtMoneyExact(proposal.currency, proposal.previouslyRefunded)}</span>

          <span className="modal-label">Restocking fee</span>
          <span className="modal-value">{fmtMoneyExact(proposal.currency, proposal.restockingFee)}</span>

          <span className="modal-label">Merchandise refund</span>
          <span className="modal-value">{fmtMoneyExact(proposal.currency, proposal.merchandiseRefund)}</span>

          <span className="modal-label">Shipping refund</span>
          <span className="modal-value">{fmtMoneyExact(proposal.currency, proposal.shippingRefund)}</span>

          <span className="modal-label">Idempotency key</span>
          <span className="modal-value" style={{ fontSize: 11 }}>{proposal.idempotencyKey}</span>

          <span className="modal-total-row">Total refundable</span>
          <span className="modal-total-row modal-value" style={{ color: '#53C89B' }}>
            {fmtMoneyExact(proposal.currency, proposal.refundableAmount)}
          </span>
        </div>

        {proposal.shipmentCancellationRequired && (
          <div className="modal-warning">
            <AlertTriangle size={15} style={{ flexShrink: 0 }} />
            <span>Shipment will be cancelled in PostgreSQL before the refund executes [CAN-01:S3].</span>
          </div>
        )}

        {proposal.citations && proposal.citations.length > 0 && (
          <div className="citation-row" style={{ marginBottom: 4 }}>
            <span className="modal-label" style={{ fontSize: 11.5 }}>Evidence:</span>
            {proposal.citations.map((c, idx) => (
              <span key={idx} className="cite-pill">{c}</span>
            ))}
          </div>
        )}

        <div className="modal-actions">
          <button
            type="button"
            className="btn btn-danger"
            disabled={confirming}
            onClick={() => onCancel(proposal)}
          >
            <Ban size={13} />
            Cancel proposal
          </button>
          <button
            type="button"
            className="btn"
            disabled={confirming}
            onClick={() => onConfirm(proposal, true)}
            title="Sends two concurrent confirmation requests with the same idempotency key"
          >
            <CopyCheck size={13} />
            Test double-click
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={confirming}
            onClick={() => onConfirm(proposal, false)}
          >
            {confirming ? (
              <>
                <Loader2 size={14} className="spin" />
                Executing…
              </>
            ) : (
              'Confirm Refund'
            )}
          </button>
        </div>
      </div>
    </div>
  );
}

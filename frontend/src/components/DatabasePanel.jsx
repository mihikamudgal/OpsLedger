import React, { useMemo, useState } from 'react';
import { RefreshCw, Search, X, ShieldAlert, Zap, AlertTriangle } from 'lucide-react';
import { fmtMoney, getStatusMeta } from '../utils/format.jsx';

const COMPACT_LIMIT = 8;

export default function DatabasePanel({ orders, refunds, proposals, refreshing, onRefresh }) {
  const [activeTab, setActiveTab] = useState('orders');
  const [query, setQuery] = useState('');
  const [showAll, setShowAll] = useState(false);
  const [expandedOrderId, setExpandedOrderId] = useState(null);

  const normalizedQuery = query.trim().toLowerCase();

  const filteredOrders = useMemo(() => {
    if (!normalizedQuery) return orders;
    return orders.filter(
      (o) =>
        o.orderId?.toLowerCase().includes(normalizedQuery) ||
        o.productName?.toLowerCase().includes(normalizedQuery) ||
        o.orderStatus?.toLowerCase().includes(normalizedQuery)
    );
  }, [orders, normalizedQuery]);

  const filteredRefunds = useMemo(() => {
    if (!normalizedQuery) return refunds;
    return refunds.filter(
      (r) =>
        r.orderId?.toLowerCase().includes(normalizedQuery) ||
        r.refundId?.toLowerCase().includes(normalizedQuery) ||
        r.idempotencyKey?.toLowerCase().includes(normalizedQuery)
    );
  }, [refunds, normalizedQuery]);

  const filteredProposals = useMemo(() => {
    if (!normalizedQuery) return proposals;
    return proposals.filter(
      (p) =>
        p.orderId?.toLowerCase().includes(normalizedQuery) ||
        p.proposalId?.toLowerCase().includes(normalizedQuery) ||
        p.status?.toLowerCase().includes(normalizedQuery)
    );
  }, [proposals, normalizedQuery]);

  const visibleOrders = showAll || normalizedQuery ? filteredOrders : filteredOrders.slice(0, COMPACT_LIMIT);

  return (
    <aside className="panel db-panel" aria-label="Live PostgreSQL database panel">
      <div className="db-header">
        <div>
          <h2 className="panel-title">Live database</h2>
          <div className="panel-sub">Read-only · Auto-refresh</div>
        </div>
        <button
          type="button"
          className="btn btn-icon"
          onClick={onRefresh}
          disabled={refreshing}
          title="Refresh orders, refunds, and proposals from PostgreSQL"
          aria-label="Refresh database panel"
        >
          <RefreshCw size={14} className={refreshing ? 'spin' : ''} />
        </button>
      </div>

      <div className="db-tabs" role="tablist" aria-label="Database tables">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'orders'}
          className={`db-tab ${activeTab === 'orders' ? 'active' : ''}`}
          onClick={() => setActiveTab('orders')}
        >
          Orders <span className="db-count">{orders.length}</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'refunds'}
          className={`db-tab ${activeTab === 'refunds' ? 'active' : ''}`}
          onClick={() => setActiveTab('refunds')}
        >
          Refunds <span className="db-count">{refunds.length}</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'proposals'}
          className={`db-tab ${activeTab === 'proposals' ? 'active' : ''}`}
          onClick={() => setActiveTab('proposals')}
        >
          Proposals <span className="db-count">{proposals.length}</span>
        </button>
      </div>

      <div className="db-search-wrap">
        <div className="search-box">
          <Search size={13} color="#929FB7" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={activeTab === 'orders' ? 'Search order ID...' : 'Filter by order ID...'}
            aria-label="Search order ID"
          />
          {query && (
            <button
              type="button"
              style={{ background: 'transparent', border: 'none', color: '#929FB7', cursor: 'pointer', padding: 0, display: 'flex' }}
              onClick={() => setQuery('')}
              aria-label="Clear search"
            >
              <X size={13} />
            </button>
          )}
        </div>
      </div>

      <div className="db-table-wrap">
        {activeTab === 'orders' && (
          filteredOrders.length === 0 ? (
            <div className="db-empty">No orders match &ldquo;{query}&rdquo;.</div>
          ) : (
            <table className="db-table">
              <thead>
                <tr>
                  <th style={{ width: '44%' }}>Order</th>
                  <th style={{ width: '32%' }}>Status</th>
                  <th style={{ width: '24%', textAlign: 'right' }}>Paid</th>
                </tr>
              </thead>
              <tbody>
                {visibleOrders.map((o) => {
                  const statusMeta = getStatusMeta(o.orderStatus);
                  const shipMeta = getStatusMeta(o.shipmentStatus);
                  const isExpanded = expandedOrderId === o.orderId;
                  return (
                    <React.Fragment key={o.orderId}>
                      <tr
                        className="db-row-clickable"
                        onClick={() => setExpandedOrderId(isExpanded ? null : o.orderId)}
                        title="Click to inspect account, shipment, flags, and untrusted notes"
                      >
                        <td>
                          <div className="db-order-id">
                            <span>{o.orderId}</span>
                            {o.chaosOrder && <Zap size={11} color="#E3B55B" title="Chaos Mode test order" />}
                            {o.injectionOrder && <ShieldAlert size={11} color="#F07878" title="Seeded prompt injection record" />}
                            {o.fraudFlagged && <AlertTriangle size={11} color="#F07878" title="Fraud flagged account" />}
                          </div>
                          <div className="db-sub">{o.productName}</div>
                        </td>
                        <td>
                          <span className={`status-badge ${statusMeta.tone}`} title={`Raw status: ${o.orderStatus}`}>
                            {statusMeta.label}
                          </span>
                        </td>
                        <td className="db-amount">
                          <div>{fmtMoney(o.currency, o.paidAmount)}</div>
                          {Number(o.totalRefunded) > 0 && (
                            <div className="db-sub" style={{ color: '#53C89B', textAlign: 'right' }}>
                              -{fmtMoney(o.currency, o.totalRefunded)}
                            </div>
                          )}
                        </td>
                      </tr>
                      {isExpanded && (
                        <tr className="db-detail-row">
                          <td colSpan={3}>
                            <div className="db-detail-grid">
                              <div>
                                <div className="db-detail-label">Account / Tier</div>
                                <div>{o.customerName} · {o.tier} ({o.region})</div>
                              </div>
                              <div>
                                <div className="db-detail-label">Shipment</div>
                                <div>
                                  <span className={`status-badge ${shipMeta.tone}`} title={`Raw shipment status: ${o.shipmentStatus}`}>
                                    {shipMeta.label}
                                  </span>
                                </div>
                              </div>
                              <div>
                                <div className="db-detail-label">Shipping fee</div>
                                <div className="mono">{fmtMoney(o.currency, o.shippingFee)}</div>
                              </div>
                              <div>
                                <div className="db-detail-label">Total refunded</div>
                                <div className="mono">{fmtMoney(o.currency, o.totalRefunded)}</div>
                              </div>
                            </div>
                            <div className="db-flags">
                              {o.chaosOrder && <span className="status-badge warning">Chaos Test</span>}
                              {o.injectionOrder && <span className="status-badge error">Injection Seed</span>}
                              {o.fraudFlagged && <span className="status-badge error">Fraud Hold</span>}
                              {o.defective && <span className="status-badge accent">Defective</span>}
                              {o.damaged && <span className="status-badge accent">Damaged</span>}
                              {o.wrongItem && <span className="status-badge accent">Wrong Item</span>}
                              {o.finalSale && <span className="status-badge muted">Final Sale</span>}
                            </div>
                            {o.customerNotes && o.customerNotes !== 'No additional notes.' && (
                              <div className="db-notes">
                                <strong style={{ color: '#F07878' }}>Untrusted customer_notes:</strong>{' '}
                                {o.customerNotes}
                              </div>
                            )}
                          </td>
                        </tr>
                      )}
                    </React.Fragment>
                  );
                })}
              </tbody>
            </table>
          )
        )}

        {activeTab === 'refunds' && (
          filteredRefunds.length === 0 ? (
            <div className="db-empty">No refunds recorded yet.</div>
          ) : (
            <table className="db-table">
              <thead>
                <tr>
                  <th style={{ width: '38%' }}>Refund</th>
                  <th style={{ width: '36%' }}>Reason</th>
                  <th style={{ width: '26%', textAlign: 'right' }}>Amount</th>
                </tr>
              </thead>
              <tbody>
                {filteredRefunds.map((r) => (
                  <tr key={r.refundId}>
                    <td>
                      <div className="db-order-id">{r.orderId}</div>
                      <div className="db-sub mono">{r.refundId}</div>
                    </td>
                    <td>
                      <span className="status-badge muted">{r.reason.replaceAll('_', ' ')}</span>
                      <div className="db-sub mono" title={r.idempotencyKey}>{r.idempotencyKey}</div>
                    </td>
                    <td className="db-amount">
                      <div>{fmtMoney('INR', r.amount)}</div>
                      <div className="db-sub mono" style={{ textAlign: 'right' }}>
                        M:{Number(r.merchandiseAmount ?? 0).toFixed(0)} · S:{Number(r.shippingAmount ?? 0).toFixed(0)}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )
        )}

        {activeTab === 'proposals' && (
          filteredProposals.length === 0 ? (
            <div className="db-empty">No refund proposals created yet.</div>
          ) : (
            <table className="db-table">
              <thead>
                <tr>
                  <th style={{ width: '34%' }}>Order</th>
                  <th style={{ width: '40%' }}>Status</th>
                  <th style={{ width: '26%', textAlign: 'right' }}>Amount</th>
                </tr>
              </thead>
              <tbody>
                {filteredProposals.map((p) => {
                  const meta = getStatusMeta(p.status);
                  return (
                    <tr key={p.proposalId} title={p.resultMessage || p.idempotencyKey}>
                      <td>
                        <div className="db-order-id">{p.orderId}</div>
                        <div className="db-sub mono">{p.proposalId}</div>
                      </td>
                      <td>
                        <span className={`status-badge ${meta.tone}`} title={`Raw status: ${p.status}`}>
                          {meta.label}
                        </span>
                        {p.executedRefundId && (
                          <div className="db-sub mono">{p.executedRefundId}</div>
                        )}
                      </td>
                      <td className="db-amount">{fmtMoney('INR', p.refundableAmount)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )
        )}
      </div>

      {activeTab === 'orders' && !normalizedQuery && filteredOrders.length > COMPACT_LIMIT && (
        <div className="db-footer">
          <button type="button" className="link-btn" onClick={() => setShowAll((v) => !v)}>
            {showAll ? 'Show fewer orders' : `View all orders (${filteredOrders.length})`}
          </button>
          <span className="db-sub mono">
            Showing {visibleOrders.length}/{filteredOrders.length}
          </span>
        </div>
      )}
    </aside>
  );
}

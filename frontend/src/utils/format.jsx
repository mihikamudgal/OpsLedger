import React from 'react';
import { FileText } from 'lucide-react';

const API_BASE = import.meta.env.VITE_API_BASE || '';

export async function apiFetch(path, options = {}) {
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

export function fmtMoney(currency, val) {
  const num = Number(val ?? 0);
  const symbol = !currency || currency.toUpperCase() === 'INR' ? '₹' : `${currency.toUpperCase()} `;
  return `${symbol}${num.toLocaleString('en-IN', {
    minimumFractionDigits: num % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  })}`;
}

export function fmtMoneyExact(currency, val) {
  const num = Number(val ?? 0);
  const code = (currency || 'INR').toUpperCase();
  return `${code} ${num.toLocaleString('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
}

export function formatCitationLabel(raw) {
  if (!raw) return '';
  return String(raw).trim();
}

export function getStatusMeta(status) {
  const raw = String(status || '').trim();
  const s = raw.toUpperCase();

  const map = {
    ANSWERED: { label: 'Answered', tone: 'success' },
    EXECUTED: { label: 'Executed', tone: 'success' },
    ELIGIBLE: { label: 'Eligible', tone: 'success' },
    DELIVERED: { label: 'Delivered', tone: 'success' },
    FOUND: { label: 'Found', tone: 'success' },
    ORDER_SUMMARY: { label: 'Order Found', tone: 'success' },
    OK: { label: 'OK', tone: 'success' },
    COMMITTED: { label: 'Committed', tone: 'success' },
    COMPENSATED: { label: 'Compensated', tone: 'warning' },

    AWAITING_CONFIRMATION: { label: 'Pending Approval', tone: 'warning' },
    PENDING: { label: 'Pending', tone: 'warning' },
    PROCESSING: { label: 'Processing', tone: 'warning' },
    CONFIRMED: { label: 'Confirmed', tone: 'warning' },
    ESCALATE: { label: 'Escalated', tone: 'warning' },
    ESCALATED: { label: 'Escalated', tone: 'warning' },
    COMPENSATED_AND_ESCALATED: { label: 'Compensated · Escalated', tone: 'warning' },
    INVALIDATED: { label: 'Invalidated', tone: 'warning' },
    INVALIDATED_STALE_PROPOSAL: { label: 'Stale Proposal', tone: 'warning' },
    PARTIALLY_REFUNDED: { label: 'Partially Refunded', tone: 'warning' },
    DELAYED: { label: 'Delayed', tone: 'warning' },
    NEEDS_ORDER_ID: { label: 'Needs Order ID', tone: 'warning' },
    WAITING_USER: { label: 'Waiting Input', tone: 'warning' },
    SERVICE_UNAVAILABLE_503: { label: 'HTTP 503 Retry', tone: 'warning' },
    GATEWAY_TIMEOUT_504: { label: 'HTTP 504 Timeout', tone: 'warning' },

    REFUSED_INJECTION: { label: 'Injection Blocked', tone: 'error' },
    BLOCKED: { label: 'Blocked', tone: 'error' },
    INELIGIBLE: { label: 'Ineligible', tone: 'error' },
    REJECTED_POLICY: { label: 'Policy Denied', tone: 'error' },
    REJECTED: { label: 'Cancelled', tone: 'error' },
    FAILED: { label: 'Failed', tone: 'error' },
    FAILED_ESCALATED: { label: 'Failed · Escalated', tone: 'error' },
    ERROR: { label: 'Error', tone: 'error' },
    CANCELLED: { label: 'Cancelled', tone: 'error' },
    LOST: { label: 'Lost', tone: 'error' },
    CONFIRMATION_REQUIRED: { label: 'Approval Required', tone: 'error' },
    CONFLICT: { label: 'Conflict', tone: 'error' },

    ALREADY_EXECUTED_IDEMPOTENT: { label: 'Idempotent Replay', tone: 'muted' },
    REPLAY: { label: 'Idempotent Replay', tone: 'muted' },
    CONCURRENT_IDEMPOTENT_REPLAY: { label: 'Duplicate Blocked', tone: 'muted' },
    REFUNDED: { label: 'Refunded', tone: 'muted' },
    SHIPPED: { label: 'Shipped', tone: 'muted' },
    IN_TRANSIT: { label: 'In Transit', tone: 'muted' },
    NOT_FOUND: { label: 'Not Found', tone: 'muted' },
    INVALID_ORDER_ID: { label: 'Invalid ID', tone: 'muted' },
    BAD_REQUEST: { label: 'Invalid Request', tone: 'muted' },
  };

  if (map[s]) {
    return { ...map[s], raw };
  }
  return { label: raw ? raw.replaceAll('_', ' ') : 'Unknown', tone: 'muted', raw };
}

/**
 * Pure React safe Markdown + inline policy citation renderer.
 * Never uses dangerouslySetInnerHTML.
 */
function renderInline(text, keyPrefix = 'i') {
  const tokenRegex = /(\[[A-Z]+-\d+:S\d+\]|\*\*[^*]+\*\*|\*[^*\n]+\*|`[^`]+`)/g;
  const parts = String(text).split(tokenRegex);

  return parts.map((part, idx) => {
    const key = `${keyPrefix}-${idx}`;
    if (/^\[[A-Z]+-\d+:S\d+\]$/.test(part)) {
      return (
        <span key={key} className="cite-pill" title={`Policy citation ${part}`}>
          <FileText size={10} />
          {part}
        </span>
      );
    }
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return <strong key={key}>{part.slice(2, -2)}</strong>;
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length > 2) {
      return <em key={key}>{part.slice(1, -1)}</em>;
    }
    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
      return <code key={key}>{part.slice(1, -1)}</code>;
    }
    return <React.Fragment key={key}>{part}</React.Fragment>;
  });
}

export function renderSafeMarkdown(text) {
  if (!text) return null;
  const lines = String(text).replace(/\r\n/g, '\n').split('\n');
  const elements = [];
  let listType = null;
  let listItems = [];
  let inCode = false;
  let codeLines = [];

  const flushList = (key) => {
    if (!listItems.length) return;
    const Tag = listType === 'ol' ? 'ol' : 'ul';
    elements.push(<Tag key={key}>{listItems}</Tag>);
    listItems = [];
    listType = null;
  };

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];

    if (line.trim().startsWith('```')) {
      flushList(`list-${i}`);
      if (inCode) {
        elements.push(
          <pre key={`code-${i}`}>
            <code>{codeLines.join('\n')}</code>
          </pre>
        );
        codeLines = [];
        inCode = false;
      } else {
        inCode = true;
      }
      continue;
    }

    if (inCode) {
      codeLines.push(line);
      continue;
    }

    const trimmed = line.trim();
    if (!trimmed) {
      flushList(`list-${i}`);
      continue;
    }

    const headingMatch = trimmed.match(/^(#{1,3})\s+(.+)$/);
    if (headingMatch) {
      flushList(`list-${i}`);
      const level = headingMatch[1].length;
      const Tag = level === 1 ? 'h1' : level === 2 ? 'h2' : 'h3';
      elements.push(<Tag key={`h-${i}`}>{renderInline(headingMatch[2], `h-${i}`)}</Tag>);
      continue;
    }

    const ulMatch = trimmed.match(/^[-*]\s+(.+)$/);
    if (ulMatch) {
      if (listType && listType !== 'ul') flushList(`list-${i}`);
      listType = 'ul';
      listItems.push(<li key={`li-${i}`}>{renderInline(ulMatch[1], `li-${i}`)}</li>);
      continue;
    }

    const olMatch = trimmed.match(/^\d+\.\s+(.+)$/);
    if (olMatch) {
      if (listType && listType !== 'ol') flushList(`list-${i}`);
      listType = 'ol';
      listItems.push(<li key={`li-${i}`}>{renderInline(olMatch[1], `li-${i}`)}</li>);
      continue;
    }

    flushList(`list-${i}`);
    elements.push(<p key={`p-${i}`}>{renderInline(trimmed, `p-${i}`)}</p>);
  }

  flushList('list-end');
  if (inCode && codeLines.length) {
    elements.push(
      <pre key="code-end">
        <code>{codeLines.join('\n')}</code>
      </pre>
    );
  }
  return elements;
}

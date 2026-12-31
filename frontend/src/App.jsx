import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, XCircle } from 'lucide-react';
import Header from './components/Header.jsx';
import Sidebar from './components/Sidebar.jsx';
import ChatPanel from './components/ChatPanel.jsx';
import DatabasePanel from './components/DatabasePanel.jsx';
import ApprovalModal from './components/ApprovalModal.jsx';
import { apiFetch } from './utils/format.jsx';

function makeConversationId() {
  return `CONV-${Math.random().toString(36).slice(2, 10).toUpperCase()}`;
}

export default function App() {
  const [conversationId, setConversationId] = useState(makeConversationId);
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);

  const [dbConnected, setDbConnected] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [chaos, setChaos] = useState({ enabled: false, maxRetries: 3 });
  const [chaosUpdating, setChaosUpdating] = useState(false);
  const [resettingChaos, setResettingChaos] = useState(false);

  const [presets, setPresets] = useState([]);
  const [activePresetId, setActivePresetId] = useState(null);

  const [orders, setOrders] = useState([]);
  const [refunds, setRefunds] = useState([]);
  const [proposals, setProposals] = useState([]);

  const [modalProposal, setModalProposal] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [bannerError, setBannerError] = useState('');

  const refreshData = useCallback(async () => {
    setRefreshing(true);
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
      setDbConnected(true);
      setBannerError('');
    } catch (err) {
      setDbConnected(false);
      setBannerError(`Unable to reach backend API (${err.message}). Verify Spring Boot is running on port 8080.`);
    } finally {
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    refreshData();
    apiFetch('/api/ops/presets')
      .then(setPresets)
      .catch(() => {});
  }, [refreshData]);

  const activePendingProposal = (() => {
    for (let i = messages.length - 1; i >= 0; i--) {
      const p = messages[i].proposal;
      if (p && p.status === 'PENDING') {
        const live = proposals.find((row) => row.proposalId === p.proposalId);
        if (!live || live.status === 'PENDING') return p;
      }
    }
    return null;
  })();

  const handleToggleChaos = async (nextVal) => {
    setChaosUpdating(true);
    try {
      const updated = await apiFetch('/api/chaos/toggle', {
        method: 'POST',
        body: JSON.stringify({ enabled: nextVal }),
      });
      setChaos(updated);
      setBannerError('');
    } catch (err) {
      setBannerError(`Failed to update Chaos Mode: ${err.message}`);
    } finally {
      setChaosUpdating(false);
    }
  };

  const handleResetChaos = async () => {
    setResettingChaos(true);
    try {
      const updated = await apiFetch('/api/chaos/reset-counters', { method: 'POST' });
      setChaos(updated);
      setBannerError('');
    } catch (err) {
      setBannerError(`Failed to reset chaos counters: ${err.message}`);
    } finally {
      setResettingChaos(false);
    }
  };

  const markProposalStatusInMessages = (proposalId, nextStatus) => {
    setMessages((prev) =>
      prev.map((m) =>
        m.proposal && m.proposal.proposalId === proposalId
          ? { ...m, proposal: { ...m.proposal, status: nextStatus } }
          : m
      )
    );
  };

  const sendMessage = async (textOverride, skipUserEcho = false) => {
    const text = (textOverride ?? input).trim();
    if (!text || sending) return;
    if (!textOverride) setInput('');
    setSending(true);
    setBannerError('');

    if (!skipUserEcho) {
      setMessages((prev) => [...prev, { role: 'user', content: text }]);
    }

    try {
      const resp = await apiFetch('/api/agent/chat', {
        method: 'POST',
        body: JSON.stringify({ conversationId, message: text }),
      });

      if (resp.invalidatedPreviousProposal) {
        setMessages((prev) =>
          prev.map((m) =>
            m.proposal && m.proposal.status === 'PENDING'
              ? { ...m, proposal: { ...m.proposal, status: 'INVALIDATED' } }
              : m
          )
        );
        setModalProposal(null);
      }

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

      await refreshData();
    } catch (err) {
      setBannerError(err.message);
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: `Request failed: ${err.message}`,
          status: 'ERROR',
          trace: [],
          retryPrompt: text,
        },
      ]);
    } finally {
      setSending(false);
    }
  };

  const handleSelectPreset = async (preset) => {
    setActivePresetId(preset.id);
    if (preset.enableChaos && !chaos.enabled) {
      await handleToggleChaos(true);
    }
    await sendMessage(preset.prompt);
  };

  const handleConfirmProposal = async (proposal, doubleClickTest = false) => {
    if (!proposal || confirming) return;
    setConfirming(true);
    setBannerError('');

    try {
      const body = JSON.stringify({
        conversationId,
        idempotencyKey: proposal.idempotencyKey,
        humanConfirmed: true,
      });

      const responses = doubleClickTest
        ? await Promise.all([
            apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body }),
            apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body }),
          ])
        : [await apiFetch(`/api/agent/proposals/${proposal.proposalId}/confirm`, { method: 'POST', body })];

      const finalStatus = responses[0]?.execution?.status || 'EXECUTED';
      markProposalStatusInMessages(proposal.proposalId, finalStatus);

      for (const res of responses) {
        const exec = res.execution;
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

      setModalProposal(null);
      await refreshData();
    } catch (err) {
      setBannerError(`Confirmation failed: ${err.message}`);
      await refreshData();
    } finally {
      setConfirming(false);
    }
  };

  const handleCancelProposal = async (proposal) => {
    if (!proposal || confirming) return;
    setConfirming(true);
    try {
      await apiFetch(`/api/agent/proposals/${proposal.proposalId}/reject`, {
        method: 'POST',
        body: JSON.stringify({
          conversationId,
          reason: 'Cancelled by operator in approval modal.',
        }),
      });
      markProposalStatusInMessages(proposal.proposalId, 'REJECTED');
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: `Proposal \`${proposal.proposalId}\` for \`${proposal.orderId}\` was cancelled. No database changes were made.`,
          status: 'REJECTED',
          citations: [],
          trace: [],
          activeOrderId: proposal.orderId,
        },
      ]);
      setModalProposal(null);
      await refreshData();
    } catch (err) {
      setBannerError(`Failed to cancel proposal: ${err.message}`);
    } finally {
      setConfirming(false);
    }
  };

  const handleNewConversation = () => {
    setConversationId(makeConversationId());
    setMessages([]);
    setInput('');
    setActivePresetId(null);
    setModalProposal(null);
  };

  return (
    <div className="app-shell">
      <Header
        dbConnected={dbConnected}
        chaosEnabled={chaos.enabled}
        chaosUpdating={chaosUpdating}
        onToggleChaos={handleToggleChaos}
      />

      {chaos.enabled && (
        <div className="notice-banner warning" role="status">
          <div className="notice-left">
            <AlertTriangle size={14} />
            <span>
              <strong>Chaos simulation active:</strong>{' '}
              <code>{chaos.transientFailureOrderId || 'ORD-026'}</code> returns temporary HTTP 503 with retries;{' '}
              <code>{chaos.partialTimeoutOrderId || 'ORD-027'}</code> cancels shipment then times out (504) and triggers compensation.
            </span>
          </div>
          <button
            type="button"
            className="btn btn-sm"
            disabled={chaosUpdating}
            onClick={() => handleToggleChaos(false)}
          >
            Disable
          </button>
        </div>
      )}

      {bannerError && (
        <div className="notice-banner error" role="alert">
          <div className="notice-left">
            <XCircle size={14} />
            <span>{bannerError}</span>
          </div>
          <button type="button" className="btn btn-sm" onClick={refreshData}>
            Retry
          </button>
        </div>
      )}

      <main className="workspace-grid">
        <Sidebar
          presets={presets}
          activePresetId={activePresetId}
          chaosEnabled={chaos.enabled}
          sending={sending}
          resettingChaos={resettingChaos}
          onNewConversation={handleNewConversation}
          onSelectPreset={handleSelectPreset}
          onResetChaos={handleResetChaos}
        />

        <ChatPanel
          conversationId={conversationId}
          messages={messages}
          input={input}
          sending={sending}
          pendingProposal={activePendingProposal}
          onInputChange={setInput}
          onSend={(override) => sendMessage(override)}
          onRetry={(prompt) => sendMessage(prompt, true)}
          onOpenApproval={(prop) => setModalProposal(prop)}
        />

        <DatabasePanel
          orders={orders}
          refunds={refunds}
          proposals={proposals}
          refreshing={refreshing}
          onRefresh={refreshData}
        />
      </main>

      <ApprovalModal
        proposal={modalProposal}
        confirming={confirming}
        onConfirm={handleConfirmProposal}
        onCancel={handleCancelProposal}
        onClose={() => setModalProposal(null)}
      />
    </div>
  );
}

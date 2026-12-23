import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { toApiError } from '../api/client';
import {
  fetchClaims,
  fetchPolicies,
  recordPayment,
  reviewClaim,
  submitClaim,
} from '../api/services';
import type { Claim, ClaimStatus, ClaimType, PageResponse, PaymentMethod, PolicySummary } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorBanner, Loading, Pagination, SectionCard, StatusBadge, SuccessBanner } from '../components/ui';
import { CLAIM_STATUSES, formatDate, formatDateTime, formatMoney, titleCase, todayIso } from '../utils/format';

const PAGE_SIZE = 8;

const CLAIM_TYPES: ClaimType[] = [
  'HOSPITALIZATION',
  'CRITICAL_ILLNESS',
  'ACCIDENT',
  'MOTOR_DAMAGE',
  'DEATH',
  'MATURITY',
  'OTHER',
];

const PAYMENT_METHODS: PaymentMethod[] = ['NET_BANKING', 'UPI', 'CARD', 'CASH', 'CHEQUE'];

type StaffAction = 'APPROVE' | 'REJECT' | 'SETTLE';

interface ActionModalState {
  claim: Claim;
  action: StaffAction;
}

export default function ClaimsPage() {
  const { user, hasRole } = useAuth();
  const isStaff = hasRole('ADMIN', 'AGENT');
  const isCustomer = user?.role === 'CUSTOMER';
  const [searchParams, setSearchParams] = useSearchParams();
  const policyIdParam = searchParams.get('policyId');
  const policyId = policyIdParam ? Number(policyIdParam) : undefined;

  const [statusFilter, setStatusFilter] = useState<ClaimStatus | ''>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<Claim> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);

  // customer claim form
  const [showClaimForm, setShowClaimForm] = useState(false);
  const [policies, setPolicies] = useState<PolicySummary[]>([]);
  const [claimPolicyId, setClaimPolicyId] = useState(policyId ? String(policyId) : '');
  const [claimType, setClaimType] = useState<ClaimType>('HOSPITALIZATION');
  const [incidentDate, setIncidentDate] = useState(todayIso());
  const [description, setDescription] = useState('');
  const [claimedAmount, setClaimedAmount] = useState('');
  const [claimFormError, setClaimFormError] = useState('');

  // staff action modal
  const [modal, setModal] = useState<ActionModalState | null>(null);
  const [approvedAmount, setApprovedAmount] = useState('');
  const [remarks, setRemarks] = useState('');
  const [settleMethod, setSettleMethod] = useState<PaymentMethod>('NET_BANKING');
  const [modalError, setModalError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setData(
        await fetchClaims({
          page,
          size: PAGE_SIZE,
          status: statusFilter || undefined,
          policyId,
        }),
      );
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [page, statusFilter, policyId]);

  useEffect(() => {
    void load();
  }, [load]);

  // Customers need their ACTIVE policies for the claim form.
  useEffect(() => {
    if (!isCustomer) return;
    fetchPolicies({ status: 'ACTIVE', size: 100, sort: 'createdAt,desc' })
      .then((result) => setPolicies(result.content))
      .catch(() => setPolicies([]));
  }, [isCustomer]);

  useEffect(() => {
    if (policyId) {
      setClaimPolicyId(String(policyId));
    }
  }, [policyId]);

  const clearPolicyFilter = () => {
    searchParams.delete('policyId');
    setSearchParams(searchParams);
    setPage(0);
  };

  const changeStatusFilter = (value: ClaimStatus | '') => {
    setStatusFilter(value);
    setPage(0);
  };

  // ------------------------------------------------------ customer submit

  const handleSubmitClaim = async (event: FormEvent) => {
    event.preventDefault();
    setClaimFormError('');
    setSuccess('');
    const amount = Number(claimedAmount);
    if (!claimPolicyId) {
      setClaimFormError('Select the policy you want to claim on.');
      return;
    }
    if (!incidentDate) {
      setClaimFormError('Incident date is required.');
      return;
    }
    if (!description.trim()) {
      setClaimFormError('Describe what happened.');
      return;
    }
    if (!Number.isFinite(amount) || amount <= 0) {
      setClaimFormError('Enter a claimed amount greater than zero.');
      return;
    }
    setBusy(true);
    try {
      const claim = await submitClaim({
        policyId: Number(claimPolicyId),
        claimType,
        incidentDate,
        description: description.trim(),
        claimedAmount: amount,
      });
      setSuccess(`Claim ${claim.claimNumber} submitted. An agent will review it shortly.`);
      setShowClaimForm(false);
      setDescription('');
      setClaimedAmount('');
      setClaimType('HOSPITALIZATION');
      setIncidentDate(todayIso());
      setPage(0);
      await load();
    } catch (err) {
      setClaimFormError(toApiError(err).message);
    } finally {
      setBusy(false);
    }
  };

  // ------------------------------------------------------- staff workflow

  const startReview = async (claim: Claim) => {
    setBusy(true);
    setActionError('');
    setSuccess('');
    try {
      await reviewClaim(claim.id, { status: 'UNDER_REVIEW' });
      setSuccess(`Claim ${claim.claimNumber} moved to UNDER_REVIEW.`);
      await load();
    } catch (err) {
      setActionError(toApiError(err).message);
    } finally {
      setBusy(false);
    }
  };

  const openModal = (claim: Claim, action: StaffAction) => {
    setModal({ claim, action });
    setModalError('');
    setRemarks('');
    setSettleMethod('NET_BANKING');
    setApprovedAmount(action === 'APPROVE' ? String(claim.approvedAmount ?? claim.claimedAmount) : '');
  };

  const closeModal = () => {
    setModal(null);
    setModalError('');
  };

  const handleModalSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!modal) return;
    setModalError('');
    setBusy(true);
    setActionError('');
    setSuccess('');
    try {
      if (modal.action === 'APPROVE') {
        const amount = Number(approvedAmount);
        if (!Number.isFinite(amount) || amount <= 0) {
          setModalError('Enter an approved amount greater than zero.');
          return;
        }
        await reviewClaim(modal.claim.id, {
          status: 'APPROVED',
          approvedAmount: amount,
          remarks: remarks.trim() || undefined,
        });
        setSuccess(`Claim ${modal.claim.claimNumber} approved for ${formatMoney(amount)}. Record settlement when ready.`);
      } else if (modal.action === 'REJECT') {
        if (!remarks.trim()) {
          setModalError('Remarks are required when rejecting a claim.');
          return;
        }
        await reviewClaim(modal.claim.id, { status: 'REJECTED', remarks: remarks.trim() });
        setSuccess(`Claim ${modal.claim.claimNumber} rejected.`);
      } else {
        await recordPayment({
          paymentType: 'CLAIM_SETTLEMENT',
          policyId: modal.claim.policyId,
          claimId: modal.claim.id,
          amount: Number(modal.claim.approvedAmount || 0),
          method: settleMethod,
          notes: `Settlement of ${modal.claim.claimNumber}`,
        });
        setSuccess(`Claim ${modal.claim.claimNumber} settled for ${formatMoney(Number(modal.claim.approvedAmount || 0))}.`);
      }
      closeModal();
      await load();
    } catch (err) {
      setModalError(toApiError(err).message);
    } finally {
      setBusy(false);
    }
  };

  const statusesForFilter = CLAIM_STATUSES;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>{isStaff ? 'Claims' : 'My claims'}</h1>
          <p className="muted">
            {isStaff
              ? 'Review submitted claims, approve or reject them with remarks, then record the settlement payment.'
              : 'Track your claims. Submit a new claim on any ACTIVE policy.'}
          </p>
        </div>
        {isCustomer && (
          <button
            type="button"
            className="btn btn-primary"
            data-testid="new-claim-button"
            onClick={() => {
              setShowClaimForm((open) => !open);
              setClaimFormError('');
            }}
          >
            {showClaimForm ? 'Close form' : 'Submit new claim'}
          </button>
        )}
      </div>

      {success && <SuccessBanner message={success} />}
      {actionError && <ErrorBanner message={actionError} />}

      {isCustomer && showClaimForm && (
        <SectionCard title="Submit a claim" subtitle="Claims are accepted only on ACTIVE policies within the cover period.">
          <form className="inline-form" onSubmit={handleSubmitClaim} noValidate data-testid="claim-form">
            {claimFormError && <ErrorBanner message={claimFormError} />}
            <div className="field-grid">
              <label className="field">
                <span>Policy</span>
                <select
                  data-testid="claim-policy"
                  value={claimPolicyId}
                  onChange={(e) => setClaimPolicyId(e.target.value)}
                >
                  <option value="">Select an active policy</option>
                  {policies.map((policy) => (
                    <option key={policy.id} value={policy.id}>
                      {policy.policyNumber} - {policy.planName} (cover {formatMoney(policy.coverageAmount)})
                    </option>
                  ))}
                </select>
                {policies.length === 0 && (
                  <span className="field-hint">You have no ACTIVE policies. Buy a policy or pay the premium on a lapsed policy first.</span>
                )}
              </label>
              <label className="field">
                <span>Claim type</span>
                <select
                  data-testid="claim-type"
                  value={claimType}
                  onChange={(e) => setClaimType(e.target.value as ClaimType)}
                >
                  {CLAIM_TYPES.map((type) => (
                    <option key={type} value={type}>
                      {titleCase(type)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>Incident date</span>
                <input
                  data-testid="claim-incident-date"
                  type="date"
                  max={todayIso()}
                  value={incidentDate}
                  onChange={(e) => setIncidentDate(e.target.value)}
                />
                <span className="field-hint">Between the policy start date and today</span>
              </label>
              <label className="field">
                <span>Claimed amount (INR)</span>
                <input
                  data-testid="claim-amount"
                  type="number"
                  min="1"
                  step="0.01"
                  value={claimedAmount}
                  onChange={(e) => setClaimedAmount(e.target.value)}
                  placeholder="20000"
                />
                <span className="field-hint">Cannot exceed the policy coverage amount</span>
              </label>
            </div>
            <label className="field">
              <span>What happened?</span>
              <textarea
                data-testid="claim-description"
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Describe the incident, treatment or damage"
              />
            </label>
            <div className="inline-controls">
              <button type="submit" className="btn btn-primary" data-testid="claim-submit" disabled={busy}>
                {busy ? 'Submitting...' : 'Submit claim'}
              </button>
              <button type="button" className="btn btn-secondary" onClick={() => setShowClaimForm(false)}>
                Cancel
              </button>
            </div>
          </form>
        </SectionCard>
      )}

      <SectionCard>
        <div className="filter-bar">
          <label className="field">
            <span>Status</span>
            <select
              data-testid="claims-status-filter"
              value={statusFilter}
              onChange={(e) => changeStatusFilter(e.target.value as ClaimStatus | '')}
            >
              <option value="">All statuses</option>
              {statusesForFilter.map((status) => (
                <option key={status} value={status}>
                  {titleCase(status)}
                </option>
              ))}
            </select>
          </label>
          {policyId && (
            <div className="filter-actions">
              <span className="chip">
                Policy filter active
                <button type="button" className="chip-close" aria-label="Clear policy filter" onClick={clearPolicyFilter}>
                  &times;
                </button>
              </span>
            </div>
          )}
        </div>
      </SectionCard>

      <SectionCard className="table-card">
        {loading && <Loading label="Loading claims..." />}
        {!loading && error && <ErrorBanner message={error} onRetry={load} />}
        {!loading && !error && data && data.content.length === 0 && (
          <EmptyState
            title="No claims found"
            hint={isCustomer ? 'Submit a claim on an active policy to see it here.' : 'No claims match the current filter.'}
          />
        )}
        {!loading && !error && data && data.content.length > 0 && (
          <>
            <div className="table-wrap">
              <table className="table" data-testid="claims-table">
                <thead>
                  <tr>
                    <th>Claim</th>
                    <th>Policy</th>
                    {isStaff && <th>Customer</th>}
                    <th>Type</th>
                    <th>Incident</th>
                    <th className="num">Claimed</th>
                    <th className="num">Approved</th>
                    <th>Status</th>
                    {isStaff && <th aria-label="Actions" />}
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((claim) => (
                    <tr key={claim.id}>
                      <td>
                        <span className="link-strong">{claim.claimNumber}</span>
                        <div className="cell-sub">Submitted {formatDateTime(claim.submittedAt)}</div>
                      </td>
                      <td>
                        <Link className="link" to={`/policies/${claim.policyId}`}>
                          {claim.policyNumber}
                        </Link>
                        <div className="cell-sub">{claim.planName}</div>
                      </td>
                      {isStaff && <td>{claim.customerName}</td>}
                      <td>{titleCase(claim.claimType)}</td>
                      <td>{formatDate(claim.incidentDate)}</td>
                      <td className="num">{formatMoney(claim.claimedAmount)}</td>
                      <td className="num">{claim.approvedAmount !== undefined ? formatMoney(claim.approvedAmount) : '-'}</td>
                      <td>
                        <StatusBadge status={claim.status} />
                        {claim.reviewerName && <div className="cell-sub">{claim.reviewerName}</div>}
                      </td>
                      {isStaff && (
                        <td className="cell-actions">
                          {claim.status === 'SUBMITTED' && (
                            <button
                              type="button"
                              className="btn btn-small btn-primary"
                              data-testid={`review-claim-${claim.id}`}
                              disabled={busy}
                              onClick={() => startReview(claim)}
                            >
                              Start review
                            </button>
                          )}
                          {claim.status === 'UNDER_REVIEW' && (
                            <>
                              <button
                                type="button"
                                className="btn btn-small btn-success"
                                data-testid={`approve-claim-${claim.id}`}
                                disabled={busy}
                                onClick={() => openModal(claim, 'APPROVE')}
                              >
                                Approve
                              </button>
                              <button
                                type="button"
                                className="btn btn-small btn-danger-ghost"
                                data-testid={`reject-claim-${claim.id}`}
                                disabled={busy}
                                onClick={() => openModal(claim, 'REJECT')}
                              >
                                Reject
                              </button>
                            </>
                          )}
                          {claim.status === 'APPROVED' && (
                            <button
                              type="button"
                              className="btn btn-small btn-success"
                              data-testid={`settle-claim-${claim.id}`}
                              disabled={busy}
                              onClick={() => openModal(claim, 'SETTLE')}
                            >
                              Settle
                            </button>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onChange={setPage} />
          </>
        )}
      </SectionCard>

      {modal && (
        <div className="modal-backdrop" role="presentation" onClick={closeModal}>
          <div
            className="modal modal-small"
            role="dialog"
            aria-modal="true"
            aria-label="Claim action"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-head">
              <div>
                <h2>
                  {modal.action === 'APPROVE' ? 'Approve claim' : modal.action === 'REJECT' ? 'Reject claim' : 'Settle claim'}
                </h2>
                <p className="muted">
                  {modal.claim.claimNumber} &middot; {modal.claim.customerName} &middot; claimed{' '}
                  {formatMoney(modal.claim.claimedAmount)}
                </p>
              </div>
              <button type="button" className="btn btn-small btn-secondary" onClick={closeModal}>
                Close
              </button>
            </div>
            <form className="inline-form" onSubmit={handleModalSubmit} noValidate>
              {modalError && <ErrorBanner message={modalError} />}
              {modal.action === 'APPROVE' && (
                <>
                  <label className="field">
                    <span>Approved amount (INR)</span>
                    <input
                      data-testid="modal-approved-amount"
                      type="number"
                      min="1"
                      step="0.01"
                      value={approvedAmount}
                      onChange={(e) => setApprovedAmount(e.target.value)}
                    />
                    <span className="field-hint">Cannot exceed the claimed amount of {formatMoney(modal.claim.claimedAmount)}</span>
                  </label>
                  <label className="field">
                    <span>Remarks (optional)</span>
                    <textarea
                      data-testid="modal-remarks"
                      rows={3}
                      value={remarks}
                      onChange={(e) => setRemarks(e.target.value)}
                      placeholder="Approved after document check"
                    />
                  </label>
                </>
              )}
              {modal.action === 'REJECT' && (
                <label className="field">
                  <span>Remarks (required)</span>
                  <textarea
                    data-testid="modal-remarks"
                    rows={3}
                    value={remarks}
                    onChange={(e) => setRemarks(e.target.value)}
                    placeholder="Reason for rejection"
                  />
                </label>
              )}
              {modal.action === 'SETTLE' && (
                <>
                  <p>
                    This records a <strong>CLAIM_SETTLEMENT</strong> payment of{' '}
                    <strong>{formatMoney(Number(modal.claim.approvedAmount || 0))}</strong> and marks the claim as SETTLED.
                  </p>
                  <label className="field">
                    <span>Payment method</span>
                    <select
                      data-testid="modal-settle-method"
                      value={settleMethod}
                      onChange={(e) => setSettleMethod(e.target.value as PaymentMethod)}
                    >
                      {PAYMENT_METHODS.map((method) => (
                        <option key={method} value={method}>
                          {titleCase(method)}
                        </option>
                      ))}
                    </select>
                  </label>
                </>
              )}
              <div className="inline-controls">
                <button type="submit" className="btn btn-primary" data-testid="modal-submit" disabled={busy}>
                  {busy
                    ? 'Working...'
                    : modal.action === 'APPROVE'
                      ? 'Approve claim'
                      : modal.action === 'REJECT'
                        ? 'Reject claim'
                        : 'Record settlement'}
                </button>
                <button type="button" className="btn btn-secondary" onClick={closeModal} disabled={busy}>
                  Cancel
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { toApiError } from '../api/client';
import {
  addNominee,
  fetchPayments,
  fetchPolicy,
  fetchPolicyClaims,
  recordPayment,
  removeNominee,
  updateNominee,
  updatePolicyStatus,
} from '../api/services';
import type { Claim, Nominee, Payment, PaymentMethod, PolicyDetail, PolicyStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import PremiumBreakdownCard from '../components/PremiumBreakdownCard';
import {
  EmptyState,
  ErrorBanner,
  Loading,
  SectionCard,
  StatusBadge,
  SuccessBanner,
} from '../components/ui';
import {
  allowedPolicyStatuses,
  formatDate,
  formatDateTime,
  formatMoney,
  formatPercent,
  titleCase,
} from '../utils/format';

const PAYMENT_METHODS: PaymentMethod[] = ['UPI', 'NET_BANKING', 'CARD', 'CASH', 'CHEQUE'];

interface NomineeFormState {
  name: string;
  relationship: string;
  dateOfBirth: string;
  sharePercent: string;
}

const EMPTY_NOMINEE_FORM: NomineeFormState = { name: '', relationship: '', dateOfBirth: '', sharePercent: '' };

export default function PolicyDetailPage() {
  const { id } = useParams<{ id: string }>();
  const location = useLocation();
  const { user, hasRole } = useAuth();
  const isStaff = hasRole('ADMIN', 'AGENT');

  const [policy, setPolicy] = useState<PolicyDetail | null>(null);
  const [claims, setClaims] = useState<Claim[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState(
    (location.state as { justIssued?: boolean } | null)?.justIssued ? 'Policy issued successfully. Premium snapshot stored.' : '',
  );
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);

  // nominee form
  const [showNomineeForm, setShowNomineeForm] = useState(false);
  const [editingNomineeId, setEditingNomineeId] = useState<number | null>(null);
  const [nomineeForm, setNomineeForm] = useState<NomineeFormState>(EMPTY_NOMINEE_FORM);
  const [nomineeError, setNomineeError] = useState('');

  // status + payment controls
  const [nextStatus, setNextStatus] = useState<PolicyStatus | ''>('');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('UPI');

  const load = useCallback(async () => {
    if (!id) return;
    setLoading(true);
    setError('');
    try {
      const [policyData, claimsData, paymentsData] = await Promise.all([
        fetchPolicy(id),
        fetchPolicyClaims(Number(id)),
        fetchPayments({ policyId: Number(id), size: 50 }),
      ]);
      setPolicy(policyData);
      setClaims(claimsData);
      setPayments(paymentsData.content);
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading && !policy) {
    return (
      <div className="page">
        <Loading label="Loading policy..." />
      </div>
    );
  }
  if (error || !policy) {
    return (
      <div className="page">
        <ErrorBanner message={error || 'Policy not found.'} onRetry={load} />
        <Link className="btn btn-secondary" to="/policies">
          Back to policies
        </Link>
      </div>
    );
  }

  const isOwner = user?.id === policy.customerId;
  const statusLocked = policy.status === 'CANCELLED' || policy.status === 'EXPIRED';
  const canManageNominees = (isOwner || isStaff) && !statusLocked;
  const canPayPremium = (isOwner || isStaff) && (policy.status === 'ACTIVE' || policy.status === 'LAPSED');
  const nextStatuses = allowedPolicyStatuses(policy.status);
  const canSubmitClaim = isOwner && policy.status === 'ACTIVE' && policy.nomineesComplete;

  const runAction = async (action: () => Promise<void>, successMessage: string) => {
    setBusy(true);
    setActionError('');
    setSuccess('');
    try {
      await action();
      setSuccess(successMessage);
      await load();
    } catch (err) {
      setActionError(toApiError(err).message);
    } finally {
      setBusy(false);
    }
  };

  // ------------------------------------------------------------ nominees

  const openAddNominee = () => {
    setEditingNomineeId(null);
    const remaining = Math.max(0, 100 - Number(policy.nomineeTotalShare));
    setNomineeForm({ ...EMPTY_NOMINEE_FORM, sharePercent: remaining > 0 ? String(remaining) : '' });
    setNomineeError('');
    setShowNomineeForm(true);
  };

  const openEditNominee = (nominee: Nominee) => {
    setEditingNomineeId(nominee.id);
    setNomineeForm({
      name: nominee.name,
      relationship: nominee.relationship,
      dateOfBirth: nominee.dateOfBirth || '',
      sharePercent: String(nominee.sharePercent),
    });
    setNomineeError('');
    setShowNomineeForm(true);
  };

  const closeNomineeForm = () => {
    setShowNomineeForm(false);
    setEditingNomineeId(null);
    setNomineeError('');
  };

  const handleNomineeSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setNomineeError('');
    const share = Number(nomineeForm.sharePercent);
    if (!nomineeForm.name.trim()) {
      setNomineeError('Nominee name is required.');
      return;
    }
    if (!nomineeForm.relationship.trim()) {
      setNomineeError('Relationship is required.');
      return;
    }
    if (!Number.isFinite(share) || share <= 0 || share > 100) {
      setNomineeError('Share percent must be greater than 0 and at most 100.');
      return;
    }
    const payload = {
      name: nomineeForm.name.trim(),
      relationship: nomineeForm.relationship.trim(),
      dateOfBirth: nomineeForm.dateOfBirth || undefined,
      sharePercent: share,
    };
    setBusy(true);
    try {
      if (editingNomineeId === null) {
        await addNominee(policy.id, payload);
        setSuccess(`Nominee ${payload.name} added.`);
      } else {
        await updateNominee(policy.id, editingNomineeId, payload);
        setSuccess(`Nominee ${payload.name} updated.`);
      }
      closeNomineeForm();
      setActionError('');
      await load();
    } catch (err) {
      const apiError = toApiError(err);
      setNomineeError(apiError.message);
    } finally {
      setBusy(false);
    }
  };

  const handleRemoveNominee = (nominee: Nominee) => {
    void runAction(async () => {
      await removeNominee(policy.id, nominee.id);
    }, `Nominee ${nominee.name} removed. Remaining share: ${formatPercent(Math.max(0, Number(policy.nomineeTotalShare) - Number(nominee.sharePercent)), 0)}.`);
  };

  // -------------------------------------------------------------- status

  const handleStatusChange = () => {
    if (!nextStatus) {
      setActionError('Choose the new status first.');
      return;
    }
    const target = nextStatus;
    void runAction(async () => {
      await updatePolicyStatus(policy.id, target);
      setNextStatus('');
    }, `Policy status changed to ${titleCase(target)}.`);
  };

  // ------------------------------------------------------------ payments

  const handlePayPremium = () => {
    void runAction(async () => {
      await recordPayment({
        paymentType: 'PREMIUM',
        policyId: policy.id,
        amount: Number(policy.annualPremium),
        method: paymentMethod,
        notes: `Premium payment for ${policy.policyNumber}`,
      });
    }, `Premium payment of ${formatMoney(policy.annualPremium)} recorded. Receipt is listed below.`);
  };

  const handleSettleClaim = (claim: Claim) => {
    void runAction(async () => {
      await recordPayment({
        paymentType: 'CLAIM_SETTLEMENT',
        policyId: policy.id,
        claimId: claim.id,
        amount: Number(claim.approvedAmount || 0),
        method: paymentMethod,
        notes: `Settlement of ${claim.claimNumber}`,
      });
    }, `Claim ${claim.claimNumber} settled. Receipt is listed below.`);
  };

  return (
    <div className="page">
      <div className="breadcrumb">
        <Link to="/policies">&larr; All policies</Link>
      </div>

      <div className="page-head">
        <div>
          <h1>
            {policy.policyNumber} <StatusBadge status={policy.status} />
          </h1>
          <p className="muted">
            {policy.planName} &middot; {titleCase(policy.category)} &middot; {policy.customerName} ({policy.customerEmail})
          </p>
        </div>
        <div className="head-actions">
          {isOwner && policy.status === 'ACTIVE' && (
            <Link
              className={`btn ${canSubmitClaim ? 'btn-primary' : 'btn-secondary'}`}
              to={`/claims?policyId=${policy.id}`}
              data-testid="submit-claim-link"
            >
              Submit a claim
            </Link>
          )}
        </div>
      </div>

      {success && <SuccessBanner message={success} />}
      {actionError && <ErrorBanner message={actionError} />}

      <div className="detail-grid">
        <SectionCard title="Policy summary">
          <dl className="detail-list">
            <div>
              <dt>Status</dt>
              <dd>
                <StatusBadge status={policy.status} />
              </dd>
            </div>
            <div>
              <dt>Plan</dt>
              <dd>
                {policy.planName} <span className="muted">({titleCase(policy.category)})</span>
              </dd>
            </div>
            <div>
              <dt>Customer</dt>
              <dd>
                {policy.customerName}
                <div className="cell-sub">{policy.customerEmail}</div>
              </dd>
            </div>
            <div>
              <dt>Coverage amount</dt>
              <dd>{formatMoney(policy.coverageAmount)}</dd>
            </div>
            <div>
              <dt>Term</dt>
              <dd>
                {policy.termYears} year{policy.termYears === 1 ? '' : 's'}
              </dd>
            </div>
            <div>
              <dt>Age at issue</dt>
              <dd>{policy.ageAtIssue} years</dd>
            </div>
            <div>
              <dt>Risk level</dt>
              <dd>{titleCase(policy.riskLevel)}</dd>
            </div>
            <div>
              <dt>Annual premium</dt>
              <dd className="strong">{formatMoney(policy.annualPremium)}</dd>
            </div>
            <div>
              <dt>Cover start</dt>
              <dd>{formatDate(policy.startDate)}</dd>
            </div>
            <div>
              <dt>Cover end</dt>
              <dd>{formatDate(policy.endDate)}</dd>
            </div>
            <div>
              <dt>Next premium due</dt>
              <dd>{formatDate(policy.nextDueDate)}</dd>
            </div>
            <div>
              <dt>Issued on</dt>
              <dd>{formatDateTime(policy.createdAt)}</dd>
            </div>
          </dl>

          {(canPayPremium || (isStaff && nextStatuses.length > 0)) && (
            <div className="action-panel">
              {canPayPremium && (
                <div className="action-row">
                  <div>
                    <div className="action-title">Record premium payment</div>
                    <div className="muted small">
                      Amount is fixed at the annual premium of {formatMoney(policy.annualPremium)}.
                      {policy.status === 'LAPSED' ? ' Paying now reactivates the policy.' : ''}
                    </div>
                  </div>
                  <div className="inline-controls">
                    <select
                      aria-label="Premium payment method"
                      data-testid="premium-method"
                      value={paymentMethod}
                      onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                    >
                      {PAYMENT_METHODS.map((method) => (
                        <option key={method} value={method}>
                          {titleCase(method)}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      className="btn btn-success"
                      data-testid="pay-premium"
                      disabled={busy}
                      onClick={handlePayPremium}
                    >
                      Pay {formatMoney(policy.annualPremium)}
                    </button>
                  </div>
                </div>
              )}

              {isStaff && nextStatuses.length > 0 && (
                <div className="action-row">
                  <div>
                    <div className="action-title">Change policy status</div>
                    <div className="muted small">
                      Allowed from {titleCase(policy.status)}: {nextStatuses.map(titleCase).join(', ')}
                    </div>
                  </div>
                  <div className="inline-controls">
                    <select
                      aria-label="New policy status"
                      data-testid="status-select"
                      value={nextStatus}
                      onChange={(e) => setNextStatus(e.target.value as PolicyStatus | '')}
                    >
                      <option value="">Select status</option>
                      {nextStatuses.map((status) => (
                        <option key={status} value={status}>
                          {titleCase(status)}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      data-testid="status-update"
                      disabled={busy || !nextStatus}
                      onClick={handleStatusChange}
                    >
                      Update status
                    </button>
                  </div>
                </div>
              )}
            </div>
          )}
        </SectionCard>

        <SectionCard title="Premium breakdown" subtitle="Stored snapshot of the calculation used when this policy was issued">
          <PremiumBreakdownCard breakdown={policy.premiumBreakdown} />
        </SectionCard>
      </div>

      <SectionCard
        title="Nominees"
        subtitle="Nominee shares may total at most 100%. A claim can be submitted only when they total exactly 100%."
        actions={
          canManageNominees && !showNomineeForm ? (
            <button type="button" className="btn btn-primary btn-small" data-testid="add-nominee" onClick={openAddNominee}>
              Add nominee
            </button>
          ) : undefined
        }
      >
        <div className={`nominee-status ${policy.nomineesComplete ? 'ok' : 'warn'}`} data-testid="nominee-total">
          Total nominee share: <strong>{formatPercent(policy.nomineeTotalShare, 0)}</strong>{' '}
          {policy.nomineesComplete
            ? policy.nominees.length > 0
              ? '- complete (100%)'
              : '- no nominees added'
            : `- incomplete. Add ${formatPercent(100 - Number(policy.nomineeTotalShare), 0)} more to reach 100%.`}
        </div>

        {policy.nominees.length === 0 ? (
          <EmptyState
            title="No nominees yet"
            hint={canManageNominees ? 'Add nominees so the benefit goes to the right people.' : 'No nominees have been added to this policy.'}
          />
        ) : (
          <div className="table-wrap">
            <table className="table" data-testid="nominees-table">
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Relationship</th>
                  <th>Date of birth</th>
                  <th className="num">Share</th>
                  {canManageNominees && <th aria-label="Actions" />}
                </tr>
              </thead>
              <tbody>
                {policy.nominees.map((nominee) => (
                  <tr key={nominee.id}>
                    <td>{nominee.name}</td>
                    <td>{nominee.relationship}</td>
                    <td>{nominee.dateOfBirth ? formatDate(nominee.dateOfBirth) : '-'}</td>
                    <td className="num">{formatPercent(nominee.sharePercent, 0)}</td>
                    {canManageNominees && (
                      <td className="cell-actions">
                        <button
                          type="button"
                          className="btn btn-small btn-secondary"
                          data-testid={`edit-nominee-${nominee.id}`}
                          onClick={() => openEditNominee(nominee)}
                          disabled={busy}
                        >
                          Edit
                        </button>
                        <button
                          type="button"
                          className="btn btn-small btn-danger-ghost"
                          data-testid={`remove-nominee-${nominee.id}`}
                          onClick={() => handleRemoveNominee(nominee)}
                          disabled={busy}
                        >
                          Remove
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {showNomineeForm && canManageNominees && (
          <form className="inline-form" onSubmit={handleNomineeSubmit} noValidate>
            <h3>{editingNomineeId === null ? 'Add nominee' : 'Edit nominee'}</h3>
            {nomineeError && <ErrorBanner message={nomineeError} />}
            <div className="field-grid">
              <label className="field">
                <span>Full name</span>
                <input
                  data-testid="nominee-name"
                  value={nomineeForm.name}
                  onChange={(e) => setNomineeForm({ ...nomineeForm, name: e.target.value })}
                  placeholder="Meera Raut"
                />
              </label>
              <label className="field">
                <span>Relationship</span>
                <input
                  data-testid="nominee-relationship"
                  value={nomineeForm.relationship}
                  onChange={(e) => setNomineeForm({ ...nomineeForm, relationship: e.target.value })}
                  placeholder="Mother, Spouse, Son..."
                />
              </label>
              <label className="field">
                <span>Date of birth (optional)</span>
                <input
                  data-testid="nominee-dob"
                  type="date"
                  value={nomineeForm.dateOfBirth}
                  onChange={(e) => setNomineeForm({ ...nomineeForm, dateOfBirth: e.target.value })}
                />
              </label>
              <label className="field">
                <span>Share percent</span>
                <input
                  data-testid="nominee-share"
                  type="number"
                  min="0.01"
                  max="100"
                  step="0.01"
                  value={nomineeForm.sharePercent}
                  onChange={(e) => setNomineeForm({ ...nomineeForm, sharePercent: e.target.value })}
                />
                <span className="field-hint">Total of all nominees must not exceed 100%</span>
              </label>
            </div>
            <div className="inline-controls">
              <button type="submit" className="btn btn-primary" data-testid="nominee-save" disabled={busy}>
                {editingNomineeId === null ? 'Add nominee' : 'Save changes'}
              </button>
              <button type="button" className="btn btn-secondary" onClick={closeNomineeForm} disabled={busy}>
                Cancel
              </button>
            </div>
          </form>
        )}
      </SectionCard>

      <SectionCard
        title="Claims on this policy"
        subtitle="Newest first. Staff review claims on the Claims page."
        className="table-card"
      >
        {claims.length === 0 ? (
          <EmptyState
            title="No claims on this policy"
            hint={canSubmitClaim ? 'Use "Submit a claim" above if something happened during the cover period.' : isOwner && policy.status === 'ACTIVE' ? 'Complete the nominee shares to 100% before submitting a claim.' : undefined}
          />
        ) : (
          <div className="table-wrap">
            <table className="table" data-testid="policy-claims-table">
              <thead>
                <tr>
                  <th>Claim</th>
                  <th>Type</th>
                  <th>Incident date</th>
                  <th className="num">Claimed</th>
                  <th className="num">Approved</th>
                  <th>Status</th>
                  <th>Remarks</th>
                  {isStaff && <th aria-label="Actions" />}
                </tr>
              </thead>
              <tbody>
                {claims.map((claim) => (
                  <tr key={claim.id}>
                    <td>
                      <span className="link-strong">{claim.claimNumber}</span>
                      <div className="cell-sub">Submitted {formatDateTime(claim.submittedAt)}</div>
                    </td>
                    <td>{titleCase(claim.claimType)}</td>
                    <td>{formatDate(claim.incidentDate)}</td>
                    <td className="num">{formatMoney(claim.claimedAmount)}</td>
                    <td className="num">{claim.approvedAmount !== undefined ? formatMoney(claim.approvedAmount) : '-'}</td>
                    <td>
                      <StatusBadge status={claim.status} />
                    </td>
                    <td>{claim.reviewRemarks || '-'}</td>
                    {isStaff && (
                      <td className="cell-actions">
                        {claim.status === 'APPROVED' && (
                          <button
                            type="button"
                            className="btn btn-small btn-success"
                            data-testid={`settle-claim-${claim.id}`}
                            disabled={busy}
                            onClick={() => handleSettleClaim(claim)}
                          >
                            Settle {formatMoney(claim.approvedAmount || 0)}
                          </button>
                        )}
                        {claim.status === 'SUBMITTED' || claim.status === 'UNDER_REVIEW' ? (
                          <Link className="btn btn-small btn-secondary" to="/claims">
                            Review
                          </Link>
                        ) : null}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </SectionCard>

      <SectionCard title="Payments on this policy" subtitle="Premium payments and claim settlements with receipt references" className="table-card">
        {payments.length === 0 ? (
          <EmptyState title="No payments recorded" hint={canPayPremium ? 'Use "Pay premium" in the policy summary to record the first payment.' : undefined} />
        ) : (
          <div className="table-wrap">
            <table className="table" data-testid="policy-payments-table">
              <thead>
                <tr>
                  <th>Receipt</th>
                  <th>Type</th>
                  <th>Date</th>
                  <th className="num">Amount</th>
                  <th>Method</th>
                  <th>Status</th>
                  <th>Recorded by</th>
                </tr>
              </thead>
              <tbody>
                {payments.map((payment) => (
                  <tr key={payment.id}>
                    <td>
                      <span className="mono">{payment.receiptReference}</span>
                      {payment.claimNumber && <div className="cell-sub">Claim {payment.claimNumber}</div>}
                    </td>
                    <td>{titleCase(payment.paymentType)}</td>
                    <td>{formatDate(payment.paymentDate)}</td>
                    <td className="num">{formatMoney(payment.amount)}</td>
                    <td>{titleCase(payment.method)}</td>
                    <td>
                      <StatusBadge status={payment.status} />
                    </td>
                    <td>{payment.recordedByName}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </SectionCard>
    </div>
  );
}

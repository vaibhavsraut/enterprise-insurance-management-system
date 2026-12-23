import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { toApiError } from '../api/client';
import { fetchClaims, fetchPayments, fetchPolicies, recordPayment } from '../api/services';
import type { Claim, PageResponse, Payment, PaymentMethod, PaymentType, PolicySummary } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorBanner, Loading, Pagination, SectionCard, StatusBadge, SuccessBanner } from '../components/ui';
import { formatDate, formatMoney, titleCase } from '../utils/format';

const PAGE_SIZE = 10;
const PAYMENT_METHODS: PaymentMethod[] = ['UPI', 'NET_BANKING', 'CARD', 'CASH', 'CHEQUE'];
const PAYMENT_TYPES: PaymentType[] = ['PREMIUM', 'CLAIM_SETTLEMENT'];

export default function PaymentsPage() {
  const { hasRole, user } = useAuth();
  const isStaff = hasRole('ADMIN', 'AGENT');
  const [searchParams, setSearchParams] = useSearchParams();
  const policyIdParam = searchParams.get('policyId');
  const policyId = policyIdParam ? Number(policyIdParam) : undefined;

  const [typeFilter, setTypeFilter] = useState<PaymentType | ''>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<Payment> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  // staff record-payment form
  const [showForm, setShowForm] = useState(false);
  const [policies, setPolicies] = useState<PolicySummary[]>([]);
  const [payType, setPayType] = useState<PaymentType>('PREMIUM');
  const [payPolicyId, setPayPolicyId] = useState('');
  const [approvedClaims, setApprovedClaims] = useState<Claim[]>([]);
  const [payClaimId, setPayClaimId] = useState('');
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState<PaymentMethod>('UPI');
  const [notes, setNotes] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setData(
        await fetchPayments({
          page,
          size: PAGE_SIZE,
          type: typeFilter || undefined,
          policyId,
        }),
      );
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [page, typeFilter, policyId]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (!isStaff || !showForm) return;
    fetchPolicies({ size: 100, sort: 'createdAt,desc' })
      .then((result) => setPolicies(result.content))
      .catch(() => setPolicies([]));
  }, [isStaff, showForm]);

  // When a policy is chosen for a settlement, load its APPROVED claims.
  useEffect(() => {
    if (!showForm || payType !== 'CLAIM_SETTLEMENT' || !payPolicyId) {
      setApprovedClaims([]);
      setPayClaimId('');
      return;
    }
    fetchClaims({ policyId: Number(payPolicyId), status: 'APPROVED', size: 100 })
      .then((result) => setApprovedClaims(result.content))
      .catch(() => setApprovedClaims([]));
    setPayClaimId('');
  }, [showForm, payType, payPolicyId]);

  const selectedPolicy = policies.find((policy) => String(policy.id) === payPolicyId);
  const selectedClaim = approvedClaims.find((claim) => String(claim.id) === payClaimId);

  const handlePolicyChange = (value: string) => {
    setPayPolicyId(value);
    const policy = policies.find((item) => String(item.id) === value);
    if (payType === 'PREMIUM' && policy) {
      setAmount(String(policy.annualPremium));
    } else {
      setAmount('');
    }
  };

  const handlePayTypeChange = (value: PaymentType) => {
    setPayType(value);
    setPayClaimId('');
    setAmount(value === 'PREMIUM' && selectedPolicy ? String(selectedPolicy.annualPremium) : '');
  };

  const handleClaimChange = (value: string) => {
    setPayClaimId(value);
    const claim = approvedClaims.find((item) => String(item.id) === value);
    setAmount(claim?.approvedAmount !== undefined ? String(claim.approvedAmount) : '');
  };

  const handleRecord = async (event: FormEvent) => {
    event.preventDefault();
    setFormError('');
    setSuccess('');
    const value = Number(amount);
    if (!payPolicyId) {
      setFormError('Select a policy.');
      return;
    }
    if (payType === 'CLAIM_SETTLEMENT' && !payClaimId) {
      setFormError('Select the approved claim to settle.');
      return;
    }
    if (!Number.isFinite(value) || value <= 0) {
      setFormError('Enter an amount greater than zero.');
      return;
    }
    setBusy(true);
    try {
      const payment = await recordPayment({
        paymentType: payType,
        policyId: Number(payPolicyId),
        claimId: payType === 'CLAIM_SETTLEMENT' ? Number(payClaimId) : undefined,
        amount: value,
        method,
        notes: notes.trim() || undefined,
      });
      setSuccess(
        `${titleCase(payType)} recorded. Receipt reference ${payment.receiptReference} for ${formatMoney(Number(payment.amount))}.`,
      );
      setShowForm(false);
      setNotes('');
      setPayClaimId('');
      setAmount('');
      setPage(0);
      await load();
    } catch (err) {
      setFormError(toApiError(err).message);
    } finally {
      setBusy(false);
    }
  };

  const clearPolicyFilter = () => {
    searchParams.delete('policyId');
    setSearchParams(searchParams);
    setPage(0);
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>{isStaff ? 'Payments' : 'My payments'}</h1>
          <p className="muted">
            {isStaff
              ? 'Ledger of premium payments and claim settlements. Every entry has a receipt reference.'
              : 'Premium payments and claim settlements on your policies. Pay a premium from the policy page.'}
          </p>
        </div>
        {isStaff && (
          <button
            type="button"
            className="btn btn-primary"
            data-testid="new-payment-button"
            onClick={() => {
              setShowForm((open) => !open);
              setFormError('');
            }}
          >
            {showForm ? 'Close form' : 'Record payment'}
          </button>
        )}
      </div>

      {success && <SuccessBanner message={success} />}
      {!isStaff && (
        <p className="muted small">
          Signed in as {user?.fullName}. Open any ACTIVE or LAPSED policy to pay its annual premium.
        </p>
      )}

      {isStaff && showForm && (
        <SectionCard title="Record a payment" subtitle="No payment gateway is used: this writes a ledger entry with a receipt reference.">
          <form className="inline-form" onSubmit={handleRecord} noValidate data-testid="payment-form">
            {formError && <ErrorBanner message={formError} />}
            <div className="field-grid">
              <label className="field">
                <span>Payment type</span>
                <select
                  data-testid="payment-type"
                  value={payType}
                  onChange={(e) => handlePayTypeChange(e.target.value as PaymentType)}
                >
                  {PAYMENT_TYPES.map((type) => (
                    <option key={type} value={type}>
                      {type === 'PREMIUM' ? 'Premium payment' : 'Claim settlement'}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>Policy</span>
                <select data-testid="payment-policy" value={payPolicyId} onChange={(e) => handlePolicyChange(e.target.value)}>
                  <option value="">Select a policy</option>
                  {policies.map((policy) => (
                    <option key={policy.id} value={policy.id}>
                      {policy.policyNumber} - {policy.customerName} - {titleCase(policy.status)}
                    </option>
                  ))}
                </select>
              </label>
              {payType === 'CLAIM_SETTLEMENT' && (
                <label className="field">
                  <span>Approved claim</span>
                  <select data-testid="payment-claim" value={payClaimId} onChange={(e) => handleClaimChange(e.target.value)}>
                    <option value="">Select an approved claim</option>
                    {approvedClaims.map((claim) => (
                      <option key={claim.id} value={claim.id}>
                        {claim.claimNumber} - approved {formatMoney(claim.approvedAmount || 0)}
                      </option>
                    ))}
                  </select>
                  {payPolicyId && approvedClaims.length === 0 && (
                    <span className="field-hint">This policy has no APPROVED claims waiting for settlement.</span>
                  )}
                </label>
              )}
              <label className="field">
                <span>Amount (INR)</span>
                <input
                  data-testid="payment-amount"
                  type="number"
                  min="1"
                  step="0.01"
                  value={amount}
                  onChange={(e) => setAmount(e.target.value)}
                  placeholder="Auto-filled from policy or claim"
                />
                <span className="field-hint">
                  {payType === 'PREMIUM'
                    ? 'Must equal the policy annual premium'
                    : selectedClaim
                      ? `Must equal the approved amount of ${formatMoney(selectedClaim.approvedAmount || 0)}`
                      : 'Must equal the approved claim amount'}
                </span>
              </label>
              <label className="field">
                <span>Method</span>
                <select data-testid="payment-method" value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                  {PAYMENT_METHODS.map((item) => (
                    <option key={item} value={item}>
                      {titleCase(item)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>Notes (optional)</span>
                <input
                  data-testid="payment-notes"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="e.g. Annual premium - first year"
                />
              </label>
            </div>
            <div className="inline-controls">
              <button type="submit" className="btn btn-primary" data-testid="payment-submit" disabled={busy}>
                {busy ? 'Recording...' : 'Record payment'}
              </button>
              <button type="button" className="btn btn-secondary" onClick={() => setShowForm(false)}>
                Cancel
              </button>
            </div>
          </form>
        </SectionCard>
      )}

      <SectionCard>
        <div className="filter-bar">
          <label className="field">
            <span>Type</span>
            <select
              data-testid="payments-type-filter"
              value={typeFilter}
              onChange={(e) => {
                setTypeFilter(e.target.value as PaymentType | '');
                setPage(0);
              }}
            >
              <option value="">All payments</option>
              {PAYMENT_TYPES.map((type) => (
                <option key={type} value={type}>
                  {type === 'PREMIUM' ? 'Premium payments' : 'Claim settlements'}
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
        {loading && <Loading label="Loading payments..." />}
        {!loading && error && <ErrorBanner message={error} onRetry={load} />}
        {!loading && !error && data && data.content.length === 0 && (
          <EmptyState
            title="No payments found"
            hint={isStaff ? 'Record a payment to create the first ledger entry.' : 'Pay a premium on an active or lapsed policy to see it here.'}
          />
        )}
        {!loading && !error && data && data.content.length > 0 && (
          <>
            <div className="table-wrap">
              <table className="table" data-testid="payments-table">
                <thead>
                  <tr>
                    <th>Receipt</th>
                    <th>Type</th>
                    <th>Policy</th>
                    <th className="num">Amount</th>
                    <th>Method</th>
                    <th>Date</th>
                    <th>Recorded by</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((payment) => (
                    <tr key={payment.id}>
                      <td>
                        <span className="mono">{payment.receiptReference}</span>
                        {payment.notes && <div className="cell-sub">{payment.notes}</div>}
                      </td>
                      <td>{titleCase(payment.paymentType)}</td>
                      <td>
                        <Link className="link" to={`/policies/${payment.policyId}`}>
                          {payment.policyNumber}
                        </Link>
                        {payment.claimNumber && <div className="cell-sub">Claim {payment.claimNumber}</div>}
                      </td>
                      <td className="num">{formatMoney(payment.amount)}</td>
                      <td>{titleCase(payment.method)}</td>
                      <td>{formatDate(payment.paymentDate)}</td>
                      <td>{payment.recordedByName}</td>
                      <td>
                        <StatusBadge status={payment.status} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onChange={setPage} />
          </>
        )}
      </SectionCard>
    </div>
  );
}

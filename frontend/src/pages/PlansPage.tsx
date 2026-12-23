import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { toApiError } from '../api/client';
import { createPolicy, fetchPlans, quotePremium } from '../api/services';
import type { Plan, PolicyCategory, PremiumBreakdown, RiskLevel } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import PremiumBreakdownCard from '../components/PremiumBreakdownCard';
import { EmptyState, ErrorBanner, Loading, SectionCard } from '../components/ui';
import { ageFromDateOfBirth, formatMoney, RISK_LEVELS, titleCase } from '../utils/format';

const CATEGORIES: Array<'ALL' | PolicyCategory> = ['ALL', 'LIFE', 'HEALTH', 'MOTOR'];

const CATEGORY_HINT: Record<PolicyCategory, string> = {
  LIFE: 'Life cover',
  HEALTH: 'Health cover',
  MOTOR: 'Motor cover',
};

interface QuoteForm {
  age: string;
  coverageAmount: string;
  termYears: string;
  riskLevel: RiskLevel;
}

export default function PlansPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [plans, setPlans] = useState<Plan[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [category, setCategory] = useState<'ALL' | PolicyCategory>('ALL');

  const [selectedPlan, setSelectedPlan] = useState<Plan | null>(null);
  const [form, setForm] = useState<QuoteForm>({ age: '30', coverageAmount: '', termYears: '1', riskLevel: 'LOW' });
  const [formError, setFormError] = useState('');
  const [quote, setQuote] = useState<PremiumBreakdown | null>(null);
  const [quotedKey, setQuotedKey] = useState('');
  const [quoting, setQuoting] = useState(false);
  const [quoteError, setQuoteError] = useState('');
  const [buying, setBuying] = useState(false);
  const [buyError, setBuyError] = useState('');

  const loadPlans = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setPlans(await fetchPlans());
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadPlans();
  }, [loadPlans]);

  const visiblePlans = useMemo(
    () => (category === 'ALL' ? plans : plans.filter((plan) => plan.category === category)),
    [plans, category],
  );

  const openQuote = (plan: Plan) => {
    const profileAge = ageFromDateOfBirth(user?.dateOfBirth);
    const age = profileAge !== null && profileAge >= plan.minAge && profileAge <= plan.maxAge ? profileAge : plan.minAge;
    setSelectedPlan(plan);
    setForm({
      age: String(age),
      coverageAmount: String(plan.minCoverage),
      termYears: String(plan.minTermYears),
      riskLevel: 'LOW',
    });
    setQuote(null);
    setQuotedKey('');
    setFormError('');
    setQuoteError('');
    setBuyError('');
  };

  const closeQuote = () => {
    setSelectedPlan(null);
    setQuote(null);
    setQuotedKey('');
  };

  const buildPayload = (plan: Plan) => ({
    planId: plan.id,
    age: Number(form.age),
    coverageAmount: Number(form.coverageAmount),
    termYears: Number(form.termYears),
    riskLevel: form.riskLevel,
  });

  const validateForm = (plan: Plan): string => {
    const age = Number(form.age);
    const coverage = Number(form.coverageAmount);
    const term = Number(form.termYears);
    if (!Number.isFinite(age) || !Number.isInteger(age)) return 'Age must be a whole number.';
    if (age < plan.minAge || age > plan.maxAge) {
      return `Age must be between ${plan.minAge} and ${plan.maxAge} for this plan.`;
    }
    if (!Number.isFinite(coverage)) return 'Enter a coverage amount.';
    if (coverage < plan.minCoverage || coverage > plan.maxCoverage) {
      return `Coverage must be between ${formatMoney(plan.minCoverage)} and ${formatMoney(plan.maxCoverage)}.`;
    }
    if (!Number.isFinite(term) || !Number.isInteger(term)) return 'Term must be a whole number of years.';
    if (term < plan.minTermYears || term > plan.maxTermYears) {
      return `Term must be between ${plan.minTermYears} and ${plan.maxTermYears} years.`;
    }
    return '';
  };

  const currentKey = (plan: Plan) => JSON.stringify(buildPayload(plan));

  const handleQuote = async (event: FormEvent) => {
    event.preventDefault();
    if (!selectedPlan) return;
    setQuoteError('');
    setBuyError('');
    const validation = validateForm(selectedPlan);
    setFormError(validation);
    if (validation) {
      setQuote(null);
      setQuotedKey('');
      return;
    }
    setQuoting(true);
    try {
      const payload = buildPayload(selectedPlan);
      const result = await quotePremium(payload);
      setQuote(result);
      setQuotedKey(JSON.stringify(payload));
    } catch (err) {
      setQuote(null);
      setQuotedKey('');
      setQuoteError(toApiError(err).message);
    } finally {
      setQuoting(false);
    }
  };

  const handleBuy = async () => {
    if (!selectedPlan || !quote) return;
    if (currentKey(selectedPlan) !== quotedKey) {
      setBuyError('The inputs changed after the quote. Calculate the premium again before buying.');
      return;
    }
    setBuying(true);
    setBuyError('');
    try {
      const policy = await createPolicy({
        planId: selectedPlan.id,
        coverageAmount: Number(form.coverageAmount),
        termYears: Number(form.termYears),
        riskLevel: form.riskLevel,
      });
      navigate(`/policies/${policy.id}`, { state: { justIssued: true } });
    } catch (err) {
      setBuyError(toApiError(err).message);
    } finally {
      setBuying(false);
    }
  };

  const quoteIsCurrent = selectedPlan ? quote !== null && quotedKey === currentKey(selectedPlan) : false;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Insurance plans</h1>
          <p className="muted">Life, health and motor plans. Get an instant premium breakdown for any plan.</p>
        </div>
        <div className="tabs" role="tablist" aria-label="Filter plans by category">
          {CATEGORIES.map((item) => (
            <button
              key={item}
              type="button"
              role="tab"
              aria-selected={category === item}
              className={`tab${category === item ? ' active' : ''}`}
              onClick={() => setCategory(item)}
            >
              {item === 'ALL' ? 'All plans' : titleCase(item)}
            </button>
          ))}
        </div>
      </div>

      {loading && <Loading label="Loading plans..." />}
      {!loading && error && <ErrorBanner message={error} onRetry={loadPlans} />}
      {!loading && !error && visiblePlans.length === 0 && (
        <EmptyState title="No plans available" hint="Ask an administrator to add insurance plans." />
      )}

      <div className="plan-grid">
        {visiblePlans.map((plan) => (
          <article className="card plan-card" key={plan.id} data-testid={`plan-card-${plan.planCode}`}>
            <div className="plan-card-top">
              <span className={`pill pill-${plan.category.toLowerCase()}`}>{titleCase(plan.category)}</span>
              <span className="plan-code">{plan.planCode}</span>
            </div>
            <h2 className="plan-name">{plan.name}</h2>
            <p className="plan-desc">{plan.description || CATEGORY_HINT[plan.category]}</p>
            <dl className="plan-facts">
              <div>
                <dt>Base premium</dt>
                <dd>{formatMoney(plan.basePremium)}</dd>
              </div>
              <div>
                <dt>Coverage</dt>
                <dd>
                  {formatMoney(plan.minCoverage)} - {formatMoney(plan.maxCoverage)}
                </dd>
              </div>
              <div>
                <dt>Age</dt>
                <dd>
                  {plan.minAge} - {plan.maxAge} years
                </dd>
              </div>
              <div>
                <dt>Term</dt>
                <dd>
                  {plan.minTermYears} - {plan.maxTermYears} years
                </dd>
              </div>
            </dl>
            <button
              type="button"
              className="btn btn-primary btn-block"
              data-testid={`plan-quote-${plan.planCode}`}
              onClick={() => openQuote(plan)}
            >
              Calculate premium
            </button>
          </article>
        ))}
      </div>

      {selectedPlan && (
        <div className="modal-backdrop" role="presentation" onClick={closeQuote}>
          <div
            className="modal"
            role="dialog"
            aria-modal="true"
            aria-label={`Premium calculator for ${selectedPlan.name}`}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-head">
              <div>
                <h2>{selectedPlan.name}</h2>
                <p className="muted">
                  {selectedPlan.planCode} &middot; base premium {formatMoney(selectedPlan.basePremium)}
                </p>
              </div>
              <button type="button" className="btn btn-small btn-secondary" onClick={closeQuote}>
                Close
              </button>
            </div>

            <form className="quote-form" onSubmit={handleQuote} noValidate>
              <div className="field-grid">
                <label className="field">
                  <span>Age (years)</span>
                  <input
                    data-testid="quote-age"
                    type="number"
                    min={selectedPlan.minAge}
                    max={selectedPlan.maxAge}
                    value={form.age}
                    onChange={(e) => setForm({ ...form, age: e.target.value })}
                  />
                  <span className="field-hint">
                    Allowed {selectedPlan.minAge}-{selectedPlan.maxAge}
                  </span>
                </label>
                <label className="field">
                  <span>Coverage amount (INR)</span>
                  <input
                    data-testid="quote-coverage"
                    type="number"
                    min={selectedPlan.minCoverage}
                    max={selectedPlan.maxCoverage}
                    step={1000}
                    value={form.coverageAmount}
                    onChange={(e) => setForm({ ...form, coverageAmount: e.target.value })}
                  />
                  <span className="field-hint">
                    {formatMoney(selectedPlan.minCoverage)} - {formatMoney(selectedPlan.maxCoverage)}
                  </span>
                </label>
                <label className="field">
                  <span>Term (years)</span>
                  <input
                    data-testid="quote-term"
                    type="number"
                    min={selectedPlan.minTermYears}
                    max={selectedPlan.maxTermYears}
                    value={form.termYears}
                    onChange={(e) => setForm({ ...form, termYears: e.target.value })}
                  />
                  <span className="field-hint">
                    Allowed {selectedPlan.minTermYears}-{selectedPlan.maxTermYears}
                  </span>
                </label>
                <label className="field">
                  <span>Risk level</span>
                  <select
                    data-testid="quote-risk"
                    value={form.riskLevel}
                    onChange={(e) => setForm({ ...form, riskLevel: e.target.value as RiskLevel })}
                  >
                    {RISK_LEVELS.map((level) => (
                      <option key={level} value={level}>
                        {titleCase(level)}
                      </option>
                    ))}
                  </select>
                  <span className="field-hint">Low &times;1.00, Medium &times;1.15, High &times;1.35</span>
                </label>
              </div>

              {formError && <ErrorBanner message={formError} />}
              {quoteError && <ErrorBanner message={quoteError} />}

              <div className="quote-actions">
                <button type="submit" className="btn btn-primary" data-testid="quote-submit" disabled={quoting}>
                  {quoting ? 'Calculating...' : 'Calculate premium'}
                </button>
                {user?.role === 'CUSTOMER' && (
                  <button
                    type="button"
                    className="btn btn-success"
                    data-testid="quote-buy"
                    disabled={!quoteIsCurrent || buying}
                    onClick={handleBuy}
                  >
                    {buying ? 'Issuing policy...' : 'Buy this policy'}
                  </button>
                )}
                {user?.role !== 'CUSTOMER' && (
                  <span className="muted small">
                    Only customers can buy online. Issue a policy for a customer with POST /api/policies and customerId.
                  </span>
                )}
              </div>
              {buyError && <ErrorBanner message={buyError} />}
            </form>

            {quote && (
              <SectionCard title="Premium breakdown" className="quote-result">
                <PremiumBreakdownCard breakdown={quote} />
                {!quoteIsCurrent && (
                  <p className="muted small">Inputs changed. Calculate the premium again to refresh this breakdown.</p>
                )}
              </SectionCard>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

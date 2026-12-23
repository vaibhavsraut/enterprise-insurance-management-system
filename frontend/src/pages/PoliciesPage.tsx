import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { toApiError } from '../api/client';
import { fetchPolicies, type PolicyQuery } from '../api/services';
import type { PageResponse, PolicyCategory, PolicyStatus, PolicySummary } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorBanner, Loading, Pagination, SectionCard, StatusBadge } from '../components/ui';
import { formatDate, formatMoney, POLICY_STATUSES, titleCase } from '../utils/format';

const PAGE_SIZE = 8;

const SORT_OPTIONS = [
  { value: 'createdAt,desc', label: 'Newest first' },
  { value: 'annualPremium,desc', label: 'Premium: high to low' },
  { value: 'annualPremium,asc', label: 'Premium: low to high' },
  { value: 'nextDueDate,asc', label: 'Renewal due soonest' },
  { value: 'policyNumber,asc', label: 'Policy number (A-Z)' },
  { value: 'customerName,asc', label: 'Customer name (A-Z)' },
];

const CATEGORY_OPTIONS: Array<'' | PolicyCategory> = ['', 'LIFE', 'HEALTH', 'MOTOR'];

export default function PoliciesPage() {
  const { user, hasRole } = useAuth();
  const isStaff = hasRole('ADMIN', 'AGENT');

  const [searchInput, setSearchInput] = useState('');
  const [query, setQuery] = useState<PolicyQuery>({ page: 0, size: PAGE_SIZE, sort: 'createdAt,desc' });
  const [data, setData] = useState<PageResponse<PolicySummary> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async (q: PolicyQuery) => {
    setLoading(true);
    setError('');
    try {
      setData(await fetchPolicies(q));
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(query);
  }, [query, load]);

  const updateQuery = (patch: Partial<PolicyQuery>) => {
    setQuery((prev) => ({ ...prev, ...patch }));
  };

  const applySearch = (event: FormEvent) => {
    event.preventDefault();
    updateQuery({ search: searchInput.trim() || undefined, page: 0 });
  };

  const clearFilters = () => {
    setSearchInput('');
    setQuery({ page: 0, size: PAGE_SIZE, sort: 'createdAt,desc' });
  };

  const hasActiveFilters = Boolean(query.search || query.status || query.category);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>{isStaff ? 'Policies' : 'My policies'}</h1>
          <p className="muted">
            {isStaff
              ? 'All issued policies. Search, filter and sort the portfolio.'
              : 'All policies that you hold. Open a policy to see the premium breakdown, nominees, claims and payments.'}
          </p>
        </div>
        {user?.role === 'CUSTOMER' && (
          <Link className="btn btn-primary" to="/plans">
            Buy a new policy
          </Link>
        )}
      </div>

      <SectionCard>
        <form className="filter-bar" onSubmit={applySearch}>
          <label className="field field-grow">
            <span>Search</span>
            <input
              data-testid="policies-search"
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Policy number, plan or customer name"
            />
          </label>
          <label className="field">
            <span>Status</span>
            <select
              data-testid="policies-status"
              value={query.status || ''}
              onChange={(e) => updateQuery({ status: (e.target.value || undefined) as PolicyStatus | undefined, page: 0 })}
            >
              <option value="">All statuses</option>
              {POLICY_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {titleCase(status)}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Category</span>
            <select
              data-testid="policies-category"
              value={query.category || ''}
              onChange={(e) => updateQuery({ category: (e.target.value || undefined) as PolicyCategory | undefined, page: 0 })}
            >
              {CATEGORY_OPTIONS.map((category) => (
                <option key={category || 'all'} value={category}>
                  {category === '' ? 'All categories' : titleCase(category)}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Sort by</span>
            <select
              data-testid="policies-sort"
              value={query.sort}
              onChange={(e) => updateQuery({ sort: e.target.value, page: 0 })}
            >
              {SORT_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </label>
          <div className="filter-actions">
            <button type="submit" className="btn btn-primary" data-testid="policies-apply">
              Apply
            </button>
            {hasActiveFilters && (
              <button type="button" className="btn btn-secondary" onClick={clearFilters}>
                Clear
              </button>
            )}
          </div>
        </form>
      </SectionCard>

      <SectionCard className="table-card">
        {loading && <Loading label="Loading policies..." />}
        {!loading && error && <ErrorBanner message={error} onRetry={() => load(query)} />}
        {!loading && !error && data && data.content.length === 0 && (
          <EmptyState
            title="No policies found"
            hint={
              hasActiveFilters
                ? 'Try a different search or clear the filters.'
                : isStaff
                  ? 'No policies have been issued yet.'
                  : 'Buy your first policy from the Plans page.'
            }
          />
        )}
        {!loading && !error && data && data.content.length > 0 && (
          <>
            <div className="table-wrap">
              <table className="table" data-testid="policies-table">
                <thead>
                  <tr>
                    <th>Policy</th>
                    <th>Plan</th>
                    {isStaff && <th>Customer</th>}
                    <th className="num">Coverage</th>
                    <th className="num">Annual premium</th>
                    <th>Status</th>
                    <th>Next due</th>
                    <th aria-label="Actions" />
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((policy) => (
                    <tr key={policy.id}>
                      <td>
                        <Link className="link-strong" to={`/policies/${policy.id}`}>
                          {policy.policyNumber}
                        </Link>
                        <div className="cell-sub">Term {policy.termYears} yr</div>
                      </td>
                      <td>
                        {policy.planName}
                        <div className="cell-sub">
                          <span className={`pill pill-${policy.category.toLowerCase()}`}>
                            {titleCase(policy.category)}
                          </span>
                        </div>
                      </td>
                      {isStaff && <td>{policy.customerName}</td>}
                      <td className="num">{formatMoney(policy.coverageAmount)}</td>
                      <td className="num">{formatMoney(policy.annualPremium)}</td>
                      <td>
                        <StatusBadge status={policy.status} />
                      </td>
                      <td>{formatDate(policy.nextDueDate)}</td>
                      <td className="cell-actions">
                        <Link className="btn btn-small btn-secondary" to={`/policies/${policy.id}`}>
                          View
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={data.page}
              totalPages={data.totalPages}
              totalElements={data.totalElements}
              onChange={(page) => updateQuery({ page })}
            />
          </>
        )}
      </SectionCard>
    </div>
  );
}

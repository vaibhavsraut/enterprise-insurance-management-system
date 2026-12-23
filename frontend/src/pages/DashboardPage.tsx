import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { toApiError } from '../api/client';
import { fetchDashboard, fetchMonthlyReport } from '../api/services';
import type { DashboardSummary, MonthlyReport } from '../api/types';
import { EmptyState, ErrorBanner, Loading, SectionCard, StatCard, StatusBadge } from '../components/ui';
import { CLAIM_STATUSES, formatDate, formatMoney, formatMoneyShort, formatNumber, monthLabel, titleCase } from '../utils/format';

export const CATEGORY_COLORS: Record<string, string> = {
  LIFE: '#2563eb',
  HEALTH: '#0d9488',
  MOTOR: '#d97706',
};

export const STATUS_COLORS: Record<string, string> = {
  SUBMITTED: '#64748b',
  UNDER_REVIEW: '#d97706',
  APPROVED: '#2563eb',
  REJECTED: '#dc2626',
  SETTLED: '#059669',
};

/** Short axis labels so all five bars fit under narrow charts. */
const STATUS_AXIS_LABELS: Record<string, string> = {
  SUBMITTED: 'Submitted',
  UNDER_REVIEW: 'In review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SETTLED: 'Settled',
};

export default function DashboardPage() {
  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [monthly, setMonthly] = useState<MonthlyReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [summaryData, monthlyData] = await Promise.all([fetchDashboard(), fetchMonthlyReport(6)]);
      setSummary(summaryData);
      setMonthly(monthlyData);
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) {
    return (
      <div className="page">
        <Loading label="Loading dashboard..." />
      </div>
    );
  }
  if (error || !summary || !monthly) {
    return (
      <div className="page">
        <ErrorBanner message={error || 'Could not load the dashboard.'} onRetry={load} />
      </div>
    );
  }

  const monthlyChart = monthly.points.map((point) => ({
    month: monthLabel(point.month),
    Premiums: Number(point.premiumCollected),
    Settlements: Number(point.claimsSettled),
  }));
  const mixChart = summary.policyMix.map((item) => ({
    name: titleCase(item.category),
    category: item.category,
    value: item.policyCount,
    premium: Number(item.annualisedPremium),
  }));
  const claimsChart = CLAIM_STATUSES.map((status) => ({
    status: STATUS_AXIS_LABELS[status] ?? titleCase(status),
    count: summary.claimsByStatus[status] ?? 0,
    key: status,
  }));

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Admin dashboard</h1>
          <p className="muted">Live totals from the database as of {formatDate(summary.asOfDate)}.</p>
        </div>
        <div className="head-actions">
          <Link className="btn btn-secondary" to="/reports">
            Open reports
          </Link>
          <button type="button" className="btn btn-primary" onClick={load}>
            Refresh
          </button>
        </div>
      </div>

      <div className="stat-grid" data-testid="dashboard-stats">
        <StatCard label="Total policies" value={formatNumber(summary.totalPolicies)} hint={`${summary.activePolicies} active`} tone="primary" />
        <StatCard label="Customers" value={formatNumber(summary.totalCustomers)} hint="Registered customer accounts" />
        <StatCard
          label="Premium collected"
          value={formatMoney(summary.premiumCollected)}
          hint="All recorded PREMIUM payments"
          tone="success"
        />
        <StatCard
          label="Claims settled"
          value={formatMoney(summary.claimsSettled)}
          hint="All recorded claim settlements"
          tone="warning"
        />
        <StatCard
          label="Pending claims"
          value={formatNumber(summary.pendingClaims)}
          hint={`${summary.totalClaims} claims in total`}
          tone={summary.pendingClaims > 0 ? 'danger' : 'default'}
        />
        <StatCard
          label="Lapsed / cancelled"
          value={`${summary.lapsedPolicies} / ${summary.cancelledPolicies}`}
          hint={`${summary.expiredPolicies} expired`}
        />
      </div>

      <div className="chart-grid">
        <SectionCard title="Monthly premium collection" subtitle="Last 6 months, premiums vs claim settlements">
          {monthlyChart.every((point) => point.Premiums === 0 && point.Settlements === 0) ? (
            <EmptyState title="No payments in this period" hint="Record a payment to see the chart." />
          ) : (
            <div className="chart-box">
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={monthlyChart} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                  <XAxis dataKey="month" tickLine={false} axisLine={false} fontSize={12} />
                  <YAxis tickFormatter={(value: number) => formatMoneyShort(value)} tickLine={false} axisLine={false} fontSize={11} width={70} />
                  <Tooltip formatter={(value: number | string) => formatMoney(Number(value))} />
                  <Legend />
                  <Bar dataKey="Premiums" fill="#0d9488" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="Settlements" fill="#d97706" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </SectionCard>

        <SectionCard title="Policy mix" subtitle="Policies by category">
          <div className="chart-box">
            <ResponsiveContainer width="100%" height={260}>
              <PieChart>
                <Pie
                  data={mixChart}
                  dataKey="value"
                  nameKey="name"
                  innerRadius={55}
                  outerRadius={90}
                  paddingAngle={2}
                  label={(entry: { name?: string; value?: number }) => `${entry.name}: ${entry.value}`}
                >
                  {mixChart.map((item) => (
                    <Cell key={item.category} fill={CATEGORY_COLORS[item.category] || '#64748b'} />
                  ))}
                </Pie>
                <Tooltip formatter={(value: number | string) => `${value} policies`} />
              </PieChart>
            </ResponsiveContainer>
          </div>
          <div className="legend-list">
            {summary.policyMix.map((item) => (
              <div className="legend-row" key={item.category}>
                <span className="legend-dot" style={{ background: CATEGORY_COLORS[item.category] }} />
                <span>{titleCase(item.category)}</span>
                <span className="legend-value">{item.policyCount} policies</span>
              </div>
            ))}
          </div>
        </SectionCard>

        <SectionCard title="Claims by status" subtitle="All claims grouped by their current status">
          <div className="chart-box">
            <ResponsiveContainer width="100%" height={260}>
              <BarChart data={claimsChart} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                <XAxis dataKey="status" tickLine={false} axisLine={false} fontSize={10} interval={0} />
                <YAxis allowDecimals={false} tickLine={false} axisLine={false} fontSize={11} width={30} />
                <Tooltip formatter={(value: number | string) => `${value} claims`} />
                <Bar dataKey="count" radius={[4, 4, 0, 0]}>
                  {claimsChart.map((item) => (
                    <Cell key={item.key} fill={STATUS_COLORS[item.key] || '#64748b'} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </SectionCard>
      </div>

      <SectionCard
        title={`Upcoming renewals (next ${summary.renewalWindowDays} days)`}
        subtitle="Active policies whose next premium is due soon"
        className="table-card"
      >
        {summary.upcomingRenewals.length === 0 ? (
          <EmptyState title="No renewals due soon" hint={`No active policy has a due date in the next ${summary.renewalWindowDays} days.`} />
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Policy</th>
                  <th>Customer</th>
                  <th>Plan</th>
                  <th>Due date</th>
                  <th className="num">Annual premium</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {summary.upcomingRenewals.map((renewal) => (
                  <tr key={renewal.policyId}>
                    <td>
                      <Link className="link-strong" to={`/policies/${renewal.policyId}`}>
                        {renewal.policyNumber}
                      </Link>
                    </td>
                    <td>{renewal.customerName}</td>
                    <td>{renewal.planName}</td>
                    <td>{formatDate(renewal.nextDueDate)}</td>
                    <td className="num">{formatMoney(renewal.annualPremium)}</td>
                    <td>
                      <StatusBadge status={renewal.status} />
                    </td>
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

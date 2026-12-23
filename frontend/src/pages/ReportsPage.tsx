import { useCallback, useEffect, useState } from 'react';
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
import { fetchClaimsReport, fetchMonthlyReport, fetchPolicyMixReport } from '../api/services';
import type { ClaimsReport, MonthlyReport, PolicyMixReport } from '../api/types';
import { ErrorBanner, Loading, SectionCard, StatCard } from '../components/ui';
import { CATEGORY_COLORS } from './DashboardPage';
import { formatMoney, formatMoneyShort, formatNumber, formatPercent, monthLabel, titleCase } from '../utils/format';

const MONTH_OPTIONS = [6, 12, 24];

export default function ReportsPage() {
  const [months, setMonths] = useState(12);
  const [monthly, setMonthly] = useState<MonthlyReport | null>(null);
  const [claims, setClaims] = useState<ClaimsReport | null>(null);
  const [mix, setMix] = useState<PolicyMixReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadAll = useCallback(async (monthCount: number) => {
    setLoading(true);
    setError('');
    try {
      const [monthlyData, claimsData, mixData] = await Promise.all([
        fetchMonthlyReport(monthCount),
        fetchClaimsReport(),
        fetchPolicyMixReport(),
      ]);
      setMonthly(monthlyData);
      setClaims(claimsData);
      setMix(mixData);
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll(months);
  }, [months, loadAll]);

  if (loading && !monthly) {
    return (
      <div className="page">
        <Loading label="Loading reports..." />
      </div>
    );
  }
  if (error || !monthly || !claims || !mix) {
    return (
      <div className="page">
        <ErrorBanner message={error || 'Could not load reports.'} onRetry={() => loadAll(months)} />
      </div>
    );
  }

  const monthlyChart = monthly.points.map((point) => ({
    month: monthLabel(point.month),
    Premiums: Number(point.premiumCollected),
    Settlements: Number(point.claimsSettled),
  }));
  const statusChart = Object.entries(claims.claimsByStatus).map(([status, count]) => ({
    status: { UNDER_REVIEW: 'In review' }[status] ?? titleCase(status),
    count,
  }));
  const mixChart = mix.mix.map((item) => ({
    name: titleCase(item.category),
    category: item.category,
    value: item.policyCount,
  }));
  const totalMixCount = mix.mix.reduce((sum, item) => sum + item.policyCount, 0);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Reports &amp; analytics</h1>
          <p className="muted">Monthly premium collection, claims ratio and policy mix. Every number is aggregated by SQL.</p>
        </div>
        <div className="tabs" role="tablist" aria-label="Report period">
          {MONTH_OPTIONS.map((option) => (
            <button
              key={option}
              type="button"
              role="tab"
              aria-selected={months === option}
              className={`tab${months === option ? ' active' : ''}`}
              onClick={() => setMonths(option)}
            >
              Last {option} months
            </button>
          ))}
        </div>
      </div>

      {loading && <Loading label="Refreshing reports..." />}

      <div className="stat-grid">
        <StatCard
          label={`Premiums collected (${months} months)`}
          value={formatMoney(monthly.totalPremiumCollected)}
          hint={`${monthly.fromMonth} to ${monthly.toMonth}`}
          tone="success"
        />
        <StatCard label={`Claims settled (${months} months)`} value={formatMoney(monthly.totalClaimsSettled)} hint="Settlement payments" tone="warning" />
        <StatCard label="Total claimed amount" value={formatMoney(claims.totalClaimedAmount)} hint={`${claims.totalClaims} claims`} />
        <StatCard label="Total approved amount" value={formatMoney(claims.totalApprovedAmount)} hint="Approved + settled claims" />
        <StatCard
          label="Claims ratio"
          value={formatPercent(claims.claimsRatioPercent)}
          hint="Settled amount / claimed amount"
          tone="primary"
        />
        <StatCard
          label="Approval rate"
          value={formatPercent(claims.approvalRatePercent)}
          hint={`${claims.approvedOrSettledClaims} of ${claims.decidedClaims} decided claims`}
          tone="primary"
        />
      </div>

      <SectionCard
        title="Monthly premium collection"
        subtitle={`Premiums collected and claim settlements from ${monthly.fromMonth} to ${monthly.toMonth}`}
      >
        <div className="chart-box">
          <ResponsiveContainer width="100%" height={300}>
            <BarChart data={monthlyChart} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
              <XAxis dataKey="month" tickLine={false} axisLine={false} fontSize={12} />
              <YAxis tickFormatter={(value: number) => formatMoneyShort(value)} tickLine={false} axisLine={false} fontSize={11} width={80} />
              <Tooltip formatter={(value: number | string) => formatMoney(Number(value))} />
              <Legend />
              <Bar dataKey="Premiums" fill="#0d9488" radius={[4, 4, 0, 0]} />
              <Bar dataKey="Settlements" fill="#d97706" radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>
        <div className="table-wrap">
          <table className="table compact" data-testid="monthly-report-table">
            <thead>
              <tr>
                <th>Month</th>
                <th className="num">Premiums collected</th>
                <th className="num">Claims settled</th>
                <th className="num">Net (premiums - settlements)</th>
              </tr>
            </thead>
            <tbody>
              {monthly.points.map((point) => (
                <tr key={point.month}>
                  <td>{monthLabel(point.month)}</td>
                  <td className="num">{formatMoney(point.premiumCollected)}</td>
                  <td className="num">{formatMoney(point.claimsSettled)}</td>
                  <td className="num">{formatMoney(Number(point.premiumCollected) - Number(point.claimsSettled))}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <td>Total</td>
                <td className="num">{formatMoney(monthly.totalPremiumCollected)}</td>
                <td className="num">{formatMoney(monthly.totalClaimsSettled)}</td>
                <td className="num">
                  {formatMoney(Number(monthly.totalPremiumCollected) - Number(monthly.totalClaimsSettled))}
                </td>
              </tr>
            </tfoot>
          </table>
        </div>
      </SectionCard>

      <div className="chart-grid two-col">
        <SectionCard title="Policy mix" subtitle={`${formatNumber(mix.totalPolicies)} policies, annualised premium ${formatMoney(mix.annualisedPremium)}`}>
          <div className="chart-box">
            <ResponsiveContainer width="100%" height={240}>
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
          <div className="table-wrap">
            <table className="table compact">
              <thead>
                <tr>
                  <th>Category</th>
                  <th className="num">Policies</th>
                  <th className="num">Share</th>
                  <th className="num">Annualised premium</th>
                </tr>
              </thead>
              <tbody>
                {mix.mix.map((item) => (
                  <tr key={item.category}>
                    <td>{titleCase(item.category)}</td>
                    <td className="num">{formatNumber(item.policyCount)}</td>
                    <td className="num">
                      {totalMixCount > 0 ? formatPercent((item.policyCount / totalMixCount) * 100, 1) : '0.0%'}
                    </td>
                    <td className="num">{formatMoney(item.annualisedPremium)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </SectionCard>

        <SectionCard title="Claims by status" subtitle="Distribution of all claims in the system">
          <div className="chart-box">
            <ResponsiveContainer width="100%" height={240}>
              <BarChart data={statusChart} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                <XAxis dataKey="status" tickLine={false} axisLine={false} fontSize={11} interval={0} />
                <YAxis allowDecimals={false} tickLine={false} axisLine={false} fontSize={11} width={30} />
                <Tooltip formatter={(value: number | string) => `${value} claims`} />
                <Bar dataKey="count" fill="#2563eb" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <div className="table-wrap">
            <table className="table compact">
              <thead>
                <tr>
                  <th>Status</th>
                  <th className="num">Claims</th>
                </tr>
              </thead>
              <tbody>
                {Object.entries(claims.claimsByStatus).map(([status, count]) => (
                  <tr key={status}>
                    <td>{titleCase(status)}</td>
                    <td className="num">{formatNumber(count)}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <td>Total claimed / approved / settled</td>
                  <td className="num">
                    {formatMoney(claims.totalClaimedAmount)} / {formatMoney(claims.totalApprovedAmount)} /{' '}
                    {formatMoney(claims.totalSettledAmount)}
                  </td>
                </tr>
              </tfoot>
            </table>
          </div>
        </SectionCard>
      </div>
    </div>
  );
}

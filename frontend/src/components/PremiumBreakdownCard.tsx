import type { PremiumBreakdown } from '../api/types';
import { formatFactor, formatMoney, formatPercent, titleCase } from '../utils/format';

/**
 * Shows the rule-based premium calculation step by step:
 * base x age x coverage x term x risk = gross, plus tax = total.
 */
export default function PremiumBreakdownCard({ breakdown }: { breakdown: PremiumBreakdown }) {
  const b = breakdown;
  return (
    <div className="breakdown" data-testid="premium-breakdown">
      <div className="breakdown-head">
        <div>
          <div className="breakdown-plan">{b.planName}</div>
          <div className="breakdown-meta">
            Age {b.age} ({b.ageBand}) &middot; {formatMoney(b.coverageAmount)} cover &middot; {b.termYears} year
            {b.termYears === 1 ? '' : 's'} &middot; {titleCase(b.riskLevel)} risk
          </div>
        </div>
        <div className="breakdown-total">
          <div className="breakdown-total-label">Annual premium</div>
          <div className="breakdown-total-value">{formatMoney(b.totalPremium)}</div>
        </div>
      </div>

      <div className="table-wrap">
        <table className="table breakdown-table">
          <thead>
            <tr>
              <th>Component</th>
              <th>Rule</th>
              <th className="num">Amount</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>Base premium</td>
              <td>Plan base rate (5,00,000 cover, 1 year, age 18-30, low risk)</td>
              <td className="num">{formatMoney(b.basePremium)}</td>
            </tr>
            <tr>
              <td>Age band factor</td>
              <td>Age {b.age} falls in band {b.ageBand}</td>
              <td className="num">&times; {formatFactor(b.ageFactor)}</td>
            </tr>
            <tr>
              <td>Coverage factor</td>
              <td>
                {formatMoney(b.coverageAmount)} &divide; {formatMoney(500000)}
              </td>
              <td className="num">&times; {b.coverageFactor.toFixed(4)}</td>
            </tr>
            <tr>
              <td>Term factor</td>
              <td>{b.termYears} year{b.termYears === 1 ? '' : 's'} term discount</td>
              <td className="num">&times; {formatFactor(b.termFactor)}</td>
            </tr>
            <tr>
              <td>Risk factor</td>
              <td>{titleCase(b.riskLevel)} risk profile</td>
              <td className="num">&times; {formatFactor(b.riskFactor)}</td>
            </tr>
            <tr className="row-subtotal">
              <td colSpan={2}>Gross premium</td>
              <td className="num">{formatMoney(b.grossPremium)}</td>
            </tr>
            <tr>
              <td>Tax</td>
              <td>{formatPercent(b.taxPercent)} of gross premium</td>
              <td className="num">+ {formatMoney(b.taxAmount)}</td>
            </tr>
            <tr className="row-total">
              <td colSpan={2}>Total annual premium payable</td>
              <td className="num">{formatMoney(b.totalPremium)}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  );
}
